package fzmark.adapter.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fzmark.application.port.PlatformException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlatformLaunchTest {
  @TempDir Path dir;

  /** Records commands instead of starting processes. */
  static final class Recorder implements ProcessRunner {
    final List<List<String>> started = new ArrayList<>();
    final List<byte[]> inputs = new ArrayList<>();
    final List<Map<String, String>> environments = new ArrayList<>();
    final List<String> missing = new ArrayList<>();
    Integer exit = 0;

    @Override
    public Integer start(List<String> command, Map<String, String> environment, byte[] stdin,
        long waitMillis) throws IOException {
      if (missing.contains(command.get(0))) {
        throw new IOException("not found");
      }
      started.add(command);
      inputs.add(stdin);
      environments.add(environment);
      return exit;
    }

    @Override
    public int runInTerminal(List<String> command, Map<String, String> environment) {
      started.add(command);
      return 0;
    }
  }

  private static Function<String, String> env(String... pairs) {
    Map<String, String> values = new HashMap<>();
    for (int i = 0; i < pairs.length; i += 2) {
      values.put(pairs[i], pairs[i + 1]);
    }
    return values::get;
  }

  @Test
  void browserCommandsPassTheUrlAsOneArgumentWithoutAShell() throws Exception {
    String url = "https://portal.example.com/a?b=1&c=%20d#e";
    assertEquals(List.of("rundll32", "url.dll,FileProtocolHandler", url),
        SystemBrowserLauncher.command(OperatingSystem.WINDOWS, url));
    assertEquals(List.of("open", url), SystemBrowserLauncher.command(OperatingSystem.MACOS, url));
    assertEquals(List.of("xdg-open", url),
        SystemBrowserLauncher.command(OperatingSystem.OTHER, url));
    Recorder recorder = new Recorder();
    new SystemBrowserLauncher(OperatingSystem.OTHER, recorder).open(url);
    assertEquals(List.of(List.of("xdg-open", url)), recorder.started);
  }

  @Test
  void browserFailureIsReported() {
    Recorder recorder = new Recorder();
    recorder.missing.add("xdg-open");
    assertThrows(PlatformException.class,
        () -> new SystemBrowserLauncher(OperatingSystem.OTHER, recorder)
            .open("https://a.example.com/"));
  }

  @Test
  void clipboardTriesWaylandThenX11ThenAwt() throws Exception {
    Recorder recorder = new Recorder();
    recorder.missing.add("wl-copy");
    recorder.missing.add("xclip");
    SystemClipboardSupport clipboard = new SystemClipboardSupport(OperatingSystem.OTHER,
        recorder, env("WAYLAND_DISPLAY", "wayland-0", "DISPLAY", ":0"), text -> false);
    clipboard.copy("https://a.example.com/\u00e9");
    assertEquals(List.of("xsel", "--clipboard", "--input"), recorder.started.get(0));
    assertEquals("https://a.example.com/\u00e9",
        new String(recorder.inputs.get(0), java.nio.charset.StandardCharsets.UTF_8));

    List<String> awt = new ArrayList<>();
    new SystemClipboardSupport(OperatingSystem.WINDOWS, new Recorder(), env(), text -> {
      awt.add(text);
      return true;
    }).copy("x");
    assertEquals(List.of("x"), awt);
    assertThrows(PlatformException.class, () -> new SystemClipboardSupport(OperatingSystem.OTHER,
        new Recorder(), env(), text -> false).copy("x"));
  }

  private Path fakeExecutable(Path bin, String name, OperatingSystem os) throws IOException {
    Path executable = Files.createFile(bin.resolve(os == OperatingSystem.WINDOWS ? name + ".exe" : name));
    executable.toFile().setExecutable(true);
    return executable;
  }

  @Test
  void editorResolvesFromPathAndAppendsTheFile() throws Exception {
    OperatingSystem os = OperatingSystem.current();
    Path bin = Files.createDirectories(dir.resolve("bin"));
    Path code = fakeExecutable(bin, "code", os);
    Path file = dir.resolve("bookmarks.json");
    SystemEditorLauncher launcher = new SystemEditorLauncher(
        new EditorCommand("code", List.of("--wait"), false), file, os,
        env("PATH", bin.toString()), new Recorder());
    assertEquals(List.of(code.toAbsolutePath().toString(), "--wait", file.toString()),
        launcher.plan().argv());
  }

  @Test
  void missingDefaultEditorExplainsHowToFixIt() {
    SystemEditorLauncher launcher = new SystemEditorLauncher(
        new EditorCommand("code", List.of(), false), dir.resolve("b.json"),
        OperatingSystem.OTHER, env("PATH", dir.toString()), new Recorder());
    PlatformException ex = assertThrows(PlatformException.class, launcher::plan);
    assertTrue(ex.getMessage().contains("PATH"));
  }

  @Test
  void windowsVsCodeShimLaunchesCodeExeDirectly() throws Exception {
    Path install = dir.resolve("Microsoft VS Code");
    Path bin = Files.createDirectories(install.resolve("bin"));
    Files.createFile(bin.resolve("code.cmd"));
    Files.createFile(install.resolve("Code.exe"));
    Path cli = install.resolve("resources/app/out/cli.js");
    Files.createDirectories(cli.getParent());
    Files.createFile(cli);
    Path file = dir.resolve("data & more (1)").resolve("bookmarks.json");
    SystemEditorLauncher launcher = new SystemEditorLauncher(
        new EditorCommand("code", List.of(), false), file, OperatingSystem.WINDOWS,
        env("Path", bin.toString(), "PATHEXT", ".EXE;.CMD"), new Recorder());
    SystemEditorLauncher.Launch launch = launcher.plan();
    assertEquals(List.of(install.resolve("Code.exe").toString(), cli.toString(),
        file.toAbsolutePath().normalize().toString()), launch.argv());
    assertEquals("1", launch.environment().get("ELECTRON_RUN_AS_NODE"));
    assertFalse(launch.argv().contains("cmd.exe"));
  }

  @Test
  void windowsBatchEditorsRefuseCmdMetacharacters() throws Exception {
    Path bin = Files.createDirectories(dir.resolve("tools"));
    Files.createFile(bin.resolve("edit.cmd"));
    Function<String, String> environment = env("PATH", bin.toString(), "PATHEXT", ".CMD");
    SystemEditorLauncher safe = new SystemEditorLauncher(
        new EditorCommand("edit", List.of(), false), dir.resolve("plain").resolve("b.json"),
        OperatingSystem.WINDOWS, environment, new Recorder());
    assertEquals(List.of("cmd.exe", "/d", "/c", "call"), safe.plan().argv().subList(0, 4));
    SystemEditorLauncher unsafe = new SystemEditorLauncher(
        new EditorCommand("edit", List.of(), false), dir.resolve("a&b").resolve("b.json"),
        OperatingSystem.WINDOWS, environment, new Recorder());
    assertThrows(PlatformException.class, unsafe::plan);
  }

  @Test
  void terminalEditorsRunInTheForeground() throws Exception {
    OperatingSystem os = OperatingSystem.current();
    Path bin = Files.createDirectories(dir.resolve("bin"));
    fakeExecutable(bin, "vim", os);
    Recorder recorder = new Recorder();
    SystemEditorLauncher launcher = new SystemEditorLauncher(
        new EditorCommand("vim", List.of(), true), dir.resolve("b.json"), os,
        env("PATH", bin.toString()), recorder);
    assertTrue(launcher.usesTerminal());
    launcher.open();
    assertEquals(1, recorder.started.size());
  }

  @Test
  void resolverHonoursPathextOnWindows() throws Exception {
    Path bin = Files.createDirectories(dir.resolve("win"));
    Files.createFile(bin.resolve("notepad.exe"));
    ExecutableResolver resolver = new ExecutableResolver(OperatingSystem.WINDOWS,
        env("PATH", bin.toString(), "PATHEXT", ".COM;.EXE"));
    assertEquals(Optional.of(bin.resolve("notepad.exe").toAbsolutePath()),
        resolver.resolve("notepad"));
    assertEquals(Optional.empty(), resolver.resolve("missing"));
  }

  @Test
  void detectsOperatingSystems() {
    assertEquals(OperatingSystem.WINDOWS, OperatingSystem.from("Windows 11"));
    assertEquals(OperatingSystem.MACOS, OperatingSystem.from("Mac OS X"));
    assertEquals(OperatingSystem.OTHER, OperatingSystem.from("Linux"));
  }
}
