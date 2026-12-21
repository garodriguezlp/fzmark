///usr/bin/env jbang "$0" "$@" ; exit $?

//JAVA 17+

//COMPILE_OPTIONS -encoding UTF-8
//RUNTIME_OPTIONS -Dfile.encoding=UTF-8

//DEPS org.jline:jline:3.25.1
//DEPS dev.tamboui:tamboui-toolkit:0.7.0
//DEPS dev.tamboui:tamboui-jline3-backend:0.7.0
//DEPS info.picocli:picocli:4.7.6
//DEPS com.fasterxml.jackson.core:jackson-databind:2.19.1

//SOURCES adapter/cli/AddCommand.java
//SOURCES adapter/cli/CliEnvironment.java
//SOURCES adapter/cli/CliOptions.java
//SOURCES adapter/cli/EditFileCommand.java
//SOURCES adapter/cli/ExitCodes.java
//SOURCES adapter/cli/FzmarkCli.java
//SOURCES adapter/cli/JsonOutput.java
//SOURCES adapter/cli/ListCommand.java
//SOURCES adapter/cli/Listing.java
//SOURCES adapter/cli/Messages.java
//SOURCES adapter/cli/OpenCommand.java
//SOURCES adapter/cli/RootCommand.java
//SOURCES adapter/cli/SearchCommand.java
//SOURCES adapter/cli/SortModeConverter.java
//SOURCES adapter/cli/TextOutput.java
//SOURCES adapter/cli/ValidateCommand.java
//SOURCES adapter/platform/EditorCommand.java
//SOURCES adapter/platform/ExecutableResolver.java
//SOURCES adapter/platform/OperatingSystem.java
//SOURCES adapter/platform/ProcessRunner.java
//SOURCES adapter/platform/SystemBrowserLauncher.java
//SOURCES adapter/platform/SystemClipboardSupport.java
//SOURCES adapter/platform/SystemEditorLauncher.java
//SOURCES adapter/storage/BookmarkDocument.java
//SOURCES adapter/storage/JsonBookmarkStore.java
//SOURCES adapter/storage/SettingsFile.java
//SOURCES adapter/tui/BookmarkCommands.java
//SOURCES adapter/tui/BookmarkController.java
//SOURCES adapter/tui/FzmarkTui.java
//SOURCES adapter/tui/catalog/CatalogPage.java
//SOURCES adapter/tui/catalog/RowLayout.java
//SOURCES adapter/tui/catalog/SortPage.java
//SOURCES adapter/tui/details/DetailsPage.java
//SOURCES adapter/tui/editor/EditorPage.java
//SOURCES adapter/tui/shell/Page.java
//SOURCES adapter/tui/shell/Shell.java
//SOURCES adapter/tui/shell/ShellCommand.java
//SOURCES adapter/tui/shell/ShellView.java
//SOURCES adapter/tui/shell/TextField.java
//SOURCES adapter/tui/text/DisplayText.java
//SOURCES adapter/tui/text/SpanBuilder.java
//SOURCES adapter/tui/text/Styles.java
//SOURCES adapter/update/UpdateChecker.java
//SOURCES application/ActionResult.java
//SOURCES application/BookmarkDraft.java
//SOURCES application/BookmarkService.java
//SOURCES application/Catalog.java
//SOURCES application/LoadResult.java
//SOURCES application/MutationResult.java
//SOURCES application/port/BookmarkStore.java
//SOURCES application/port/BrowserLauncher.java
//SOURCES application/port/ClipboardSupport.java
//SOURCES application/port/EditorLauncher.java
//SOURCES application/port/PlatformException.java
//SOURCES application/port/Revision.java
//SOURCES application/port/StoreException.java
//SOURCES application/port/StoreSnapshot.java
//SOURCES config/FzmarkConfig.java
//SOURCES domain/bookmark/Bookmark.java
//SOURCES domain/bookmark/BookmarkField.java
//SOURCES domain/bookmark/BookmarkKey.java
//SOURCES domain/bookmark/InvalidBookmarkException.java
//SOURCES domain/bookmark/Tags.java
//SOURCES domain/bookmark/TextRules.java
//SOURCES domain/bookmark/WebUrl.java
//SOURCES domain/search/FieldRef.java
//SOURCES domain/search/FoldedText.java
//SOURCES domain/search/FuzzyMatcher.java
//SOURCES domain/search/Highlights.java
//SOURCES domain/search/Query.java
//SOURCES domain/search/SearchIndex.java
//SOURCES domain/search/SearchResult.java
//SOURCES domain/search/SortMode.java
//SOURCES domain/search/TermMatch.java

package fzmark;

import fzmark.adapter.cli.CliEnvironment;
import fzmark.adapter.cli.CliOptions;
import fzmark.adapter.cli.FzmarkCli;
import fzmark.adapter.platform.OperatingSystem;
import fzmark.adapter.platform.ProcessRunner;
import fzmark.adapter.platform.SystemBrowserLauncher;
import fzmark.adapter.platform.SystemClipboardSupport;
import fzmark.adapter.platform.SystemEditorLauncher;
import fzmark.adapter.storage.JsonBookmarkStore;
import fzmark.adapter.tui.FzmarkTui;
import fzmark.adapter.update.UpdateChecker;
import fzmark.application.BookmarkService;
import fzmark.config.FzmarkConfig;

/**
 * Composition root and the single entry point for Maven and JBang. Every JBang directive lives
 * in this file; {@code DependencyAlignmentTest} keeps it aligned with pom.xml and the sources.
 */
public final class Fzmark {
  /** Kept in sync with the Maven project version by {@code DependencyAlignmentTest}. */
  static final String VERSION = "0.1.0";

  private Fzmark() {}

  public static void main(String[] args) {
    System.exit(run(args));
  }

  static int run(String... args) {
    return FzmarkCli.commandLine(VERSION, Fzmark::environment).execute(args);
  }

  static CliEnvironment environment(CliOptions options)
      throws CliEnvironment.ConfigurationException {
    FzmarkConfig config = FzmarkConfig.resolve(options, System::getenv,
        System.getProperty("user.home"));
    OperatingSystem os = OperatingSystem.current();
    ProcessRunner processes = ProcessRunner.system();
    BookmarkService service = new BookmarkService(
        new JsonBookmarkStore(config.bookmarkFile()),
        new SystemBrowserLauncher(os, processes),
        SystemClipboardSupport.system(),
        new SystemEditorLauncher(config.editor(), config.bookmarkFile(), os, System::getenv,
            processes));
    return new CliEnvironment() {
      @Override
      public BookmarkService bookmarks() {
        return service;
      }

      @Override
      public int launchTui(String initialQuery) {
        try {
          UpdateChecker checker = config.updateCheck() ? new UpdateChecker(VERSION) : null;
          FzmarkTui tui = new FzmarkTui(service, initialQuery, checker);
          tui.run();
          tui.quitNotices().forEach(System.out::println);
          return 0;
        } catch (Exception ex) {
          System.err.println("Error: the terminal UI stopped unexpectedly ("
              + ex.getClass().getSimpleName() + ").");
          return 1;
        }
      }

      private boolean isTerminal() {
        java.io.Console console = System.console();
        if (console == null) {
          return false;
        }
        try {
          // Console.isTerminal() exists from JDK 22; earlier runtimes return null for redirects.
          return (boolean) java.io.Console.class.getMethod("isTerminal").invoke(console);
        } catch (ReflectiveOperationException | RuntimeException ex) {
          return true;
        }
      }

      @Override
      public boolean interactive() {
        return isTerminal();
      }
    };
  }
}
