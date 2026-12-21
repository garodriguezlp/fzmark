package fzmark.application.port;

/** Opens the bookmark store in the user's configured external editor. */
public interface EditorLauncher {
  void open() throws PlatformException;

  /**
   * Whether the editor runs in the current terminal (for example {@code nvim}) and therefore
   * cannot start while the full-screen TUI owns the terminal.
   */
  boolean usesTerminal();
}
