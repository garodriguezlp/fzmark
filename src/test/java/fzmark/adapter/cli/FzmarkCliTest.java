package fzmark.adapter.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fzmark.adapter.storage.JsonBookmarkStore;
import fzmark.application.BookmarkService;
import fzmark.application.port.BrowserLauncher;
import fzmark.application.port.ClipboardSupport;
import fzmark.application.port.EditorLauncher;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

class FzmarkCliTest {
  @TempDir Path dir;
  private Path file;
  private final List<String> opened = new ArrayList<>();
  private final List<String> tuiQueries = new ArrayList<>();
  private int editorOpens;
  private boolean interactive;
  private String out;
  private String err;

  @BeforeEach
  void setUp() {
    file = dir.resolve("bookmarks.json");
  }

  private int run(String... args) {
    BrowserLauncher browser = opened::add;
    ClipboardSupport clipboard = text -> { };
    EditorLauncher editor = new EditorLauncher() {
      @Override
      public void open() {
        editorOpens++;
      }

      @Override
      public boolean usesTerminal() {
        return false;
      }
    };
    CliEnvironment.Factory factory = options -> {
      BookmarkService service = new BookmarkService(
          new JsonBookmarkStore(options.file().orElse(file)), browser, clipboard, editor);
      return new CliEnvironment() {
        @Override
        public BookmarkService bookmarks() {
          return service;
        }

        @Override
        public int launchTui(String initialQuery) {
          tuiQueries.add(initialQuery);
          return 0;
        }

        @Override
        public boolean interactive() {
          return interactive;
        }
      };
    };
    CommandLine cli = FzmarkCli.commandLine("9.9.9", factory);
    StringWriter stdout = new StringWriter();
    StringWriter stderr = new StringWriter();
    cli.setOut(new PrintWriter(stdout, true));
    cli.setErr(new PrintWriter(stderr, true));
    List<String> all = new ArrayList<>(List.of("--file", file.toString()));
    all.addAll(List.of(args));
    int code = cli.execute(all.toArray(String[]::new));
    out = stdout.toString();
    err = stderr.toString();
    return code;
  }

  private void seed() {
    assertEquals(0, run("add", "https://portal.example.com/reference/architecture/v2",
        "--name", "Architecture", "--tag", "docs", "--tag", "work"));
    assertEquals(0, run("add", "https://portal.example.com/reference/archive/records/a4f8",
        "--name", "Archive"));
    assertEquals(0, run("add", "https://wiki.example.org/home?x=1&y=2", "--tag", "wiki"));
  }

  @Test
  void addListAndSearch() {
    seed();
    assertEquals(0, run("list"));
    String[] lines = out.split("\\R");
    assertEquals(3, lines.length);
    assertEquals("https://portal.example.com/reference/architecture/v2\tArchitecture\tdocs, work",
        lines[0]);
    assertEquals("https://wiki.example.org/home?x=1&y=2\t\twiki", lines[2]);
    assertEquals(0, run("search", "arch", "v2"));
    assertEquals("https://portal.example.com/reference/architecture/v2\tArchitecture\tdocs, work"
        + "\n", out);
    assertEquals(0, run("list", "--sort", "name"));
    assertTrue(out.split("\\R")[0].contains("Architecture"));
  }

  @Test
  void jsonOutputIsCleanAndParsable() throws Exception {
    seed();
    assertEquals(0, run("search", "wiki", "--json"));
    assertFalse(out.contains("\u001b"));
    var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(out);
    assertEquals(1, node.size());
    assertEquals("https://wiki.example.org/home?x=1&y=2", node.get(0).get("url").asText());
    assertEquals("", err);
  }

  @Test
  void duplicatesAndInvalidInputFailWithDistinctCodes() {
    seed();
    assertEquals(3, run("add", "https://wiki.example.org/home?x=1&y=2"));
    assertTrue(err.contains("already exists"));
    assertEquals(1, run("add", "notaurl"));
    assertEquals(2, run("list", "--sort", "size"));
    assertEquals(2, run("frobnicate"));
  }

  @Test
  void openRequiresAnUnambiguousMatchNonInteractively() {
    seed();
    assertEquals(0, run("open", "wiki"));
    assertEquals(List.of("https://wiki.example.org/home?x=1&y=2"), opened);
    assertEquals(3, run("open", "arch"));
    assertEquals(1, opened.size());
    assertTrue(err.contains("2 bookmarks match"));
    assertEquals(1, run("open", "nothing-like-this"));
  }

  @Test
  void openWithSeveralMatchesStartsTheFilteredCatalogOnATerminal() {
    seed();
    interactive = true;
    assertEquals(0, run("open", "arch"));
    assertEquals(List.of("arch"), tuiQueries);
    assertTrue(opened.isEmpty());
  }

  @Test
  void noSubcommandStartsTheCatalog() {
    assertEquals(0, run());
    assertEquals(List.of(""), tuiQueries);
  }

  @Test
  void validateReportsProblemsWithoutUrls() throws Exception {
    Files.writeString(file, "{\"version\": 1, \"bookmarks\": [{\"url\": \"https://s.example.com/"
        + "private\"}, {\"url\": \"https://s.example.com/private\"}]}");
    assertEquals(1, run("validate"));
    assertTrue(err.contains("bookmarks[1]"), err);
    assertFalse(err.contains("private"), err);
    Files.writeString(file, "{\"version\": 1, \"bookmarks\": []}");
    assertEquals(0, run("validate"));
  }

  @Test
  void malformedStoreFailsReadsWithoutTouchingTheFile() throws Exception {
    Files.writeString(file, "{ broken");
    assertEquals(1, run("list"));
    assertEquals(1, run("add", "https://a.example.com/"));
    assertEquals("{ broken", Files.readString(file));
  }

  @Test
  void editFileCreatesAMissingStoreAndOpensTheEditor() throws Exception {
    assertEquals(0, run("edit-file"));
    assertEquals(1, editorOpens);
    assertTrue(Files.exists(file));
  }

  @Test
  void printsVersion() {
    assertEquals(0, run("--version"));
    assertTrue(out.contains("9.9.9"));
  }

  @Test
  void updateCheckCanBeDisabledByEnvironmentAndOverriddenByFlag() throws Exception {
    var envOff = java.util.Map.of(fzmark.config.FzmarkConfig.UPDATE_CHECK_VARIABLE, "false");
    java.util.List<java.util.Optional<Boolean>> seen = new ArrayList<>();
    CliEnvironment.Factory factory = options -> {
      seen.add(options.updateCheck());
      var config = fzmark.config.FzmarkConfig.resolve(options, envOff::get, dir.toString());
      assertEquals(options.updateCheck().orElse(false), config.updateCheck());
      return new CliEnvironment() {
        @Override
        public BookmarkService bookmarks() {
          throw new AssertionError("unused");
        }

        @Override
        public int launchTui(String initialQuery) {
          return 0;
        }

        @Override
        public boolean interactive() {
          return false;
        }
      };
    };
    assertEquals(0, FzmarkCli.commandLine("1.0.0", factory).execute());
    assertEquals(0, FzmarkCli.commandLine("1.0.0", factory).execute("--update-check"));
    assertEquals(0, FzmarkCli.commandLine("1.0.0", factory).execute("--no-update-check"));
    assertEquals(List.of(java.util.Optional.empty(), java.util.Optional.of(true),
        java.util.Optional.of(false)), seen);
  }
}
