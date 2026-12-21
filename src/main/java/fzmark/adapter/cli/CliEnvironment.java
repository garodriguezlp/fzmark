package fzmark.adapter.cli;

import fzmark.application.BookmarkService;

/** What the CLI needs from the composition root; keeps the CLI free of concrete adapters. */
public interface CliEnvironment {
  BookmarkService bookmarks();

  /** Starts the interactive catalog, optionally pre-filtered, and returns its exit code. */
  int launchTui(String initialQuery);

  /** Whether stdin/stdout are attached to an interactive terminal. */
  boolean interactive();

  /** Creates the environment once global options are known. */
  @FunctionalInterface
  interface Factory {
    CliEnvironment create(CliOptions options) throws ConfigurationException;
  }

  /** Startup configuration is unusable; the message is shown as-is. */
  final class ConfigurationException extends Exception {
    public ConfigurationException(String message) {
      super(message);
    }
  }
}
