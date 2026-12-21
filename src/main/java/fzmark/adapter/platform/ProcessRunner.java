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
        java.util.concurrent.CompletableFuture<Void> delivery = stdin == null
            ? java.util.concurrent.CompletableFuture.completedFuture(null)
            : deliver(process, stdin);
        if (waitMillis <= 0) {
          return null;
        }
        if (process.waitFor(waitMillis, java.util.concurrent.TimeUnit.MILLISECONDS)) {
          return process.exitValue();
        }
        if (!delivery.isDone()) {
          // The child is not reading its input: stop it so it cannot block later actions.
          process.destroyForcibly();
          throw new IOException("The helper process did not accept its input in time.");
        }
        return null;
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

  /** Feeds stdin on a daemon thread so a non-reading child cannot stall the caller. */
  private static java.util.concurrent.CompletableFuture<Void> deliver(Process process,
      byte[] stdin) {
    java.util.concurrent.CompletableFuture<Void> done = new java.util.concurrent.CompletableFuture<>();
    Thread writer = new Thread(() -> {
      try (var input = process.getOutputStream()) {
        input.write(stdin);
      } catch (IOException ex) {
        // The child exited or was destroyed; its exit code reports the outcome.
      } finally {
        done.complete(null);
      }
    }, "fzmark-process-input");
    writer.setDaemon(true);
    writer.start();
    return done;
  }

  private static java.io.File nullDevice() {
    return new java.io.File(OperatingSystem.current() == OperatingSystem.WINDOWS ? "NUL"
        : "/dev/null");
  }
}
