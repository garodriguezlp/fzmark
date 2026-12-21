package fzmark.adapter.platform;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Starts processes from argument vectors (never shell strings). Replaceable in tests. */
public interface ProcessRunner {
  /**
   * Starts {@code command} detached from the terminal (no inherited output) and optionally feeds
   * {@code stdin}; waits up to {@code waitMillis} and returns the exit code, or {@code null} if
   * still running.
   */
  Integer start(List<String> command, Map<String, String> environment, byte[] stdin,
      long waitMillis) throws IOException, InterruptedException;

  /** Runs {@code command} in the foreground sharing this terminal and returns its exit code. */
  int runInTerminal(List<String> command, Map<String, String> environment)
      throws IOException, InterruptedException;

  static ProcessRunner system() {
    return new ProcessRunner() {
      @Override
      public Integer start(List<String> command, Map<String, String> environment, byte[] stdin,
          long waitMillis) throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD);
        if (stdin == null) {
          builder.redirectInput(ProcessBuilder.Redirect.from(nullDevice()));
        }
        builder.environment().putAll(environment);
        Process process = builder.start();
        if (stdin != null) {
          try (var input = process.getOutputStream()) {
            input.write(stdin);
          }
        }
        if (waitMillis <= 0) {
          return null;
        }
        return process.waitFor(waitMillis, java.util.concurrent.TimeUnit.MILLISECONDS)
            ? process.exitValue() : null;
      }

      @Override
      public int runInTerminal(List<String> command, Map<String, String> environment)
          throws IOException, InterruptedException {
        ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
        builder.environment().putAll(environment);
        return builder.start().waitFor();
      }
    };
  }

  private static java.io.File nullDevice() {
    return new java.io.File(OperatingSystem.current() == OperatingSystem.WINDOWS ? "NUL"
        : "/dev/null");
  }
}
