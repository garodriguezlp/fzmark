package fzmark.domain.bookmark;

import java.util.Objects;

/**
 * A bookmark value violates a domain rule. Messages name the offending field and rule but never
 * echo the rejected value, so they are safe to show and log.
 */
public final class InvalidBookmarkException extends IllegalArgumentException {
  private final BookmarkField field;

  public InvalidBookmarkException(BookmarkField field, String message) {
    super(Objects.requireNonNull(message));
    this.field = Objects.requireNonNull(field);
  }

  public BookmarkField field() {
    return field;
  }
}
