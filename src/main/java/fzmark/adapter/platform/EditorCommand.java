package fzmark.adapter.platform;

import java.util.List;
import java.util.Objects;

/**
 * The resolved editor configuration: an executable (name on PATH or a path), fixed arguments
 * placed before the file path, and whether it runs inside the terminal.
 */
public record EditorCommand(String executable, List<String> args, boolean terminal) {
  public static final String DEFAULT_EXECUTABLE = "code";

  public EditorCommand {
    Objects.requireNonNull(executable);
    if (executable.isBlank()) {
      throw new IllegalArgumentException("editor executable");
    }
    args = List.copyOf(args);
  }
}
