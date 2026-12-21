package fzmark.adapter.cli;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** Global options shared by every command, handed to the composition root. */
public record CliOptions(Optional<Path> file, Optional<String> editor, List<String> editorArgs,
    Optional<Boolean> updateCheck) {
  public CliOptions {
    editorArgs = List.copyOf(editorArgs);
    updateCheck = updateCheck == null ? Optional.empty() : updateCheck;
  }
}
