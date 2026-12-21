package fzmark.application.port;

import java.util.Objects;

/**
 * Opaque version of the stored catalog. A mutation must name the revision it was based on so a
 * store can refuse to overwrite changes it has not seen.
 */
public record Revision(String value) {
  /** The revision of a store whose file does not exist yet. */
  public static final Revision ABSENT = new Revision("absent");

  public Revision {
    Objects.requireNonNull(value);
  }
}
