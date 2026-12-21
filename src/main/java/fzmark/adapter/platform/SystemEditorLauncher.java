package fzmark.adapter.platform;

import fzmark.application.port.EditorLauncher;
import fzmark.application.port.PlatformException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Opens the bookmark file in the configured editor ({@code code} by default) with the absolute
 * path appended as a single argument.
 *
 * <p>Windows batch shims ({@code .cmd}/{@code .bat}) are run by {@code cmd.exe}, which would
 * interpret metacharacters in arguments. For VS Code's {@code bin\code.cmd} shim the launcher
 * starts {@code Code.exe} with its CLI script directly, as the shim itself does. Other batch
 * files are only run when no argument contains characters {@code cmd.exe} treats specially.
 */
public final class SystemEditorLauncher implements EditorLauncher {
  private static final String CMD_SPECIAL = "&|<>^%!\"()";
  /** Parentheses are harmless in a quoted executable path such as {@code Program Files (x86)}. */
  private static final String CMD_EXECUTABLE_SPECIAL = "&|<>^%!\"";
  private final EditorCommand command;
  private final Path file;
  private final OperatingSystem os;
  private final ExecutableResolver resolver;
  private final ProcessRunner processes;

  public SystemEditorLauncher(EditorCommand command, Path file, OperatingSystem os,
      Function<String, String> environment, ProcessRunner processes) {
    this.command = Objects.requireNonNull(command);
    this.file = Objects.requireNonNull(file).toAbsolutePath().normalize();
    this.os = Objects.requireNonNull(os);
    this.resolver = new ExecutableResolver(os, Objects.requireNonNull(environment));
    this.processes = Objects.requireNonNull(processes);
  }

  @Override
  public boolean usesTerminal() {
    return command.terminal();
  }

  @Override
  public void open() throws PlatformException {
    Launch launch = plan();
    try {
      if (command.terminal()) {
        int exit = processes.runInTerminal(launch.argv(), launch.environment());
        if (exit != 0) {
          throw new PlatformException("The editor exited with code " + exit + ".");
        }
        return;
      }
      Integer exit = processes.start(launch.argv(), launch.environment(), null, 1_500);
      if (exit != null && exit != 0) {
        throw new PlatformException("The editor exited with code " + exit + ".");
      }
    } catch (IOException ex) {
      throw new PlatformException("Could not start the editor '" + command.executable() + "'.",
          ex);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new PlatformException("Interrupted while starting the editor.", ex);
    }
  }

  /** The exact process to start; exposed for tests. */
  record Launch(List<String> argv, Map<String, String> environment) {}

  Launch plan() throws PlatformException {
    Path executable = resolver.resolve(command.executable()).orElseThrow(this::notFound);
    List<String> arguments = new ArrayList<>(command.args());
    arguments.add(file.toString());
    if (os == OperatingSystem.WINDOWS && isBatch(executable)) {
      Optional<Launch> vsCode = vsCodeDirect(executable, arguments);
      if (vsCode.isPresent()) {
        return vsCode.get();
      }
      // The executable is expanded by cmd.exe too (for example a literal %NAME% in its path).
      if (executable.toString().chars().anyMatch(c -> CMD_EXECUTABLE_SPECIAL.indexOf(c) >= 0)) {
        throw new PlatformException("Refusing to run " + executable.getFileName()
            + " through cmd.exe because its path has special characters; configure the "
            + "editor's .exe in config.json.");
      }
      for (String argument : arguments) {
        if (argument.chars().anyMatch(c -> CMD_SPECIAL.indexOf(c) >= 0)) {
          throw new PlatformException("Refusing to pass a path with special characters through "
              + executable.getFileName() + "; configure the editor's .exe in config.json.");
        }
      }
      List<String> argv = new ArrayList<>(List.of("cmd.exe", "/d", "/c", "call",
          executable.toString()));
      argv.addAll(arguments);
      return new Launch(argv, Map.of());
    }
    List<String> argv = new ArrayList<>();
    argv.add(executable.toString());
    argv.addAll(arguments);
    return new Launch(argv, Map.of());
  }

  private Optional<Launch> vsCodeDirect(Path shim, List<String> arguments) {
    Path bin = shim.getParent();
    String name = shim.getFileName().toString().toLowerCase(Locale.ROOT);
    if (bin == null || bin.getParent() == null || !name.startsWith("code")) {
      return Optional.empty();
    }
    Path install = bin.getParent();
    String exeName = name.startsWith("code-insiders") ? "Code - Insiders.exe" : "Code.exe";
    Path exe = install.resolve(exeName);
    Path cli = install.resolve("resources").resolve("app").resolve("out").resolve("cli.js");
    if (!Files.isRegularFile(exe) || !Files.isRegularFile(cli)) {
      return Optional.empty();
    }
    List<String> argv = new ArrayList<>(List.of(exe.toString(), cli.toString()));
    argv.addAll(arguments);
    return Optional.of(new Launch(argv, Map.of("ELECTRON_RUN_AS_NODE", "1",
        "VSCODE_DEV", "")));
  }

  private static boolean isBatch(Path executable) {
    String name = executable.getFileName().toString().toLowerCase(Locale.ROOT);
    return name.endsWith(".cmd") || name.endsWith(".bat");
  }

  private PlatformException notFound() {
    if (command.executable().equals(EditorCommand.DEFAULT_EXECUTABLE)) {
      return new PlatformException("VS Code's 'code' command was not found on PATH. Add it "
          + "(VS Code: \"Shell Command: Install 'code' command in PATH\") or configure another "
          + "editor with --editor, FZMARK_EDITOR or ~/.fzmark/config.json.");
    }
    return new PlatformException("Editor '" + command.executable() + "' was not found. Check "
        + "--editor, FZMARK_EDITOR or ~/.fzmark/config.json.");
  }
}
