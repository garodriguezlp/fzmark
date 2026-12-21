package fzmark.adapter.cli;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.ScopeType;
import picocli.CommandLine.Spec;

/** {@code fzmark} without a subcommand starts the interactive catalog. */
@Command(name = "fzmark", mixinStandardHelpOptions = true,
    description = "Keyboard-first, local-first fuzzy bookmark finder.",
    subcommands = {AddCommand.class, ListCommand.class, SearchCommand.class, OpenCommand.class,
        EditFileCommand.class, ValidateCommand.class},
    footer = {"", "Bookmarks: ~/.fzmark/bookmarks.json (override with --file).",
        "Settings:  ~/.fzmark/config.json (editor command and arguments)."})
final class RootCommand implements Callable<Integer> {
  @Spec CommandSpec spec;

  @Option(names = "--file", scope = ScopeType.INHERIT, paramLabel = "PATH",
      description = "Bookmark JSON file. Default: ~/.fzmark/bookmarks.json.")
  Path file;

  @Option(names = "--editor", scope = ScopeType.INHERIT, paramLabel = "COMMAND",
      description = "Editor for /json and edit-file. Overrides FZMARK_EDITOR and config.json. "
          + "Default: code.")
  String editor;

  @Option(names = "--editor-arg", scope = ScopeType.INHERIT, paramLabel = "ARG",
      description = "Editor argument placed before the file path. Repeatable; replaces "
          + "config.json editor.args.")
  List<String> editorArgs = new ArrayList<>();

  @Option(names = "--update-check", negatable = true, scope = ScopeType.INHERIT,
      fallbackValue = "true",
      description = "Check GitHub at startup for a newer release (sends no local data). "
          + "Env: FZMARK_UPDATE_CHECK. Default: true.")
  Boolean updateCheck;

  private final CliEnvironment.Factory factory;
  private CliEnvironment environment;

  RootCommand(CliEnvironment.Factory factory) {
    this.factory = Objects.requireNonNull(factory);
  }

  @Override
  public Integer call() throws CliEnvironment.ConfigurationException {
    return environment().launchTui("");
  }

  CliEnvironment environment() throws CliEnvironment.ConfigurationException {
    if (environment == null) {
      environment = factory.create(new CliOptions(Optional.ofNullable(file),
          Optional.ofNullable(editor), editorArgs == null ? List.of() : editorArgs,
          Optional.ofNullable(updateCheck)));
    }
    return environment;
  }

  CommandLine commandLine() {
    return spec.commandLine();
  }
}
