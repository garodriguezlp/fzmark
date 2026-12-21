package fzmark.application.port;

import java.util.Objects;

/**
 * A store operation failed. Messages are safe for display: they identify the problem and the
 * offending entry or field, never raw bookmark content.
 */
public final class StoreException extends Exception {
  public enum Kind {
    /** The file is not valid JSON. */
    MALFORMED,
    /** The file declares a schema version this build does not understand. */
    UNSUPPORTED_VERSION,
    /** The JSON is well-formed but an entry breaks a rule. */
    INVALID_DATA,
    /** The file is readable but would lose data if rewritten. */
    READ_ONLY,
    /** The file changed since the snapshot the mutation was based on. */
    CONFLICT,
    /** Reading, locking or writing failed. */
    IO
  }

  private final Kind kind;

  public StoreException(Kind kind, String message) {
    this(kind, message, null);
  }

  public StoreException(Kind kind, String message, Throwable cause) {
    super(Objects.requireNonNull(message), cause);
    this.kind = Objects.requireNonNull(kind);
  }

  public Kind kind() {
    return kind;
  }
}
