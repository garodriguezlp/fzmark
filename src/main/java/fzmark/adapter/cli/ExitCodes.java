package fzmark.adapter.cli;

/** Conventional exit codes, documented in docs/ux.md. */
final class ExitCodes {
  static final int OK = 0;
  /** Invalid data, I/O or platform failure, no match. */
  static final int FAILURE = 1;
  /** Invalid command-line usage (picocli). */
  static final int USAGE = 2;
  /** Ambiguous selection or an exact-URL duplicate. */
  static final int NOT_UNIQUE = 3;

  private ExitCodes() {}
}
