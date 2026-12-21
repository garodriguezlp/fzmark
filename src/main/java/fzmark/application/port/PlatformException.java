package fzmark.application.port;

/** An operating-system action failed; the message is safe and actionable. */
public final class PlatformException extends Exception {
  public PlatformException(String message) {
    super(message);
  }

  public PlatformException(String message, Throwable cause) {
    super(message, cause);
  }
}
