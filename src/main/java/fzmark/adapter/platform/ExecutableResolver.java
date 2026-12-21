package fzmark.adapter.platform;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

/** Resolves an executable name against PATH (and PATHEXT on Windows) without a shell. */
final class ExecutableResolver {
  private final OperatingSystem os;
  private final Function<String, String> environment;

  ExecutableResolver(OperatingSystem os, Function<String, String> environment) {
    this.os = os;
    this.environment = environment;
  }

  Optional<Path> resolve(String executable) {
    try {
      if (executable.contains("/") || executable.contains("\\")) {
        return candidates(Path.of(executable)).stream().filter(this::isExecutable).findFirst();
      }
      String path = environment.apply(os == OperatingSystem.WINDOWS ? pathVariable() : "PATH");
      if (path == null) {
        return Optional.empty();
      }
      String separator = os == OperatingSystem.WINDOWS ? ";" : ":";
      for (String directory : path.split(separator)) {
        if (directory.isBlank()) {
          continue;
        }
        for (Path candidate : candidates(Path.of(directory.replace("\"", "")).resolve(executable))) {
          if (isExecutable(candidate)) {
            return Optional.of(candidate.toAbsolutePath());
          }
        }
      }
    } catch (InvalidPathException ex) {
      return Optional.empty();
    }
    return Optional.empty();
  }

  private String pathVariable() {
    return environment.apply("PATH") != null ? "PATH" : "Path";
  }

  private List<Path> candidates(Path base) {
    List<Path> candidates = new ArrayList<>();
    if (os != OperatingSystem.WINDOWS) {
      candidates.add(base);
      return candidates;
    }
    String name = base.getFileName().toString().toLowerCase(Locale.ROOT);
    String extensions = environment.apply("PATHEXT");
    List<String> suffixes = new ArrayList<>();
    for (String ext : (extensions == null ? ".COM;.EXE;.BAT;.CMD" : extensions).split(";")) {
      if (!ext.isBlank()) {
        suffixes.add(ext.toLowerCase(Locale.ROOT));
      }
    }
    if (suffixes.stream().anyMatch(name::endsWith)) {
      candidates.add(base);
    }
    for (String suffix : suffixes) {
      candidates.add(base.resolveSibling(base.getFileName() + suffix));
    }
    return candidates;
  }

  private boolean isExecutable(Path candidate) {
    return Files.isRegularFile(candidate)
        && (os == OperatingSystem.WINDOWS || Files.isExecutable(candidate));
  }
}
