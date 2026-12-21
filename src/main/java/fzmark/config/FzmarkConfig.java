package fzmark.config;

import fzmark.adapter.cli.CliEnvironment.ConfigurationException;
import fzmark.adapter.cli.CliOptions;
import fzmark.adapter.platform.EditorCommand;
import fzmark.adapter.storage.SettingsFile;
import fzmark.adapter.storage.SettingsFile.EditorSettings;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Startup-only configuration, resolved once from CLI options, environment and
 * {@code ~/.fzmark/config.json}.
 *
 * <p>Editor executable: {@code --editor} &gt; {@code FZMARK_EDITOR} &gt; {@code editor.command}
 * &gt; {@code code}. Editor arguments: {@code --editor-arg} &gt; {@code editor.args} &gt; none.
 * {@code editor.terminal} applies only while the configured command is the one in use.
 */
public record FzmarkConfig(Path bookmarkFile, Path settingsFile, EditorCommand editor,
    boolean exitOnOpen) {
  public static final String EDITOR_VARIABLE = "FZMARK_EDITOR";

  public FzmarkConfig {
    Objects.requireNonNull(bookmarkFile);
    Objects.requireNonNull(settingsFile);
    Objects.requireNonNull(editor);
  }

  public static Path home(String userHome) {
    return Path.of(userHome).resolve(".fzmark");
  }

  public static FzmarkConfig resolve(CliOptions options, Function<String, String> environment,
      String userHome) throws ConfigurationException {
    Path home;
    try {
      home = home(userHome);
    } catch (InvalidPathException ex) {
      throw new ConfigurationException("The home directory path is not usable.");
    }
    Path settingsFile = home.resolve("config.json");
    Path bookmarkFile = options.file().orElse(home.resolve("bookmarks.json"))
        .toAbsolutePath().normalize();
    EditorSettings settings;
    try {
      settings = SettingsFile.readEditor(settingsFile);
    } catch (SettingsFile.InvalidSettingsException ex) {
      throw new ConfigurationException(ex.getMessage());
    }
    String fromEnvironment = environment.apply(EDITOR_VARIABLE);
    String executable = options.editor()
        .or(() -> fromEnvironment == null || fromEnvironment.isBlank()
            ? java.util.Optional.empty() : java.util.Optional.of(fromEnvironment.strip()))
        .or(settings::command)
        .orElse(EditorCommand.DEFAULT_EXECUTABLE);
    if (executable.isBlank()) {
      throw new ConfigurationException("The editor command must not be empty.");
    }
    List<String> args = !options.editorArgs().isEmpty() ? options.editorArgs()
        : settings.args().orElse(List.of());
    boolean terminal = settings.terminal()
        && settings.command().map(executable::equals).orElse(false);
    return new FzmarkConfig(bookmarkFile, settingsFile,
        new EditorCommand(executable, args, terminal), options.exitOnOpen());
  }
}
