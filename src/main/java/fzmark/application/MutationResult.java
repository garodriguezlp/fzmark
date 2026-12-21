package fzmark.application;

import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkField;

/** Outcome of add, update or delete. Only {@link Saved} means data reached disk. */
public sealed interface MutationResult {
  /** Committed; {@code bookmark} is the saved value, or the removed one for deletes. */
  record Saved(Catalog catalog, Bookmark bookmark) implements MutationResult {}

  /** Input breaks a rule; nothing was written. */
  record Invalid(BookmarkField field, String message) implements MutationResult {}

  /** Another bookmark already uses this exact URL; nothing was written. */
  record Duplicate(Bookmark existing) implements MutationResult {}

  /** The bookmark to change no longer exists in the current catalog. */
  record NotFound() implements MutationResult {}

  /** The store changed since the catalog was loaded, or cannot be safely rewritten. */
  record Conflict(String message) implements MutationResult {}

  /** The store could not be read or written; nothing was committed. */
  record Failed(String message) implements MutationResult {}
}
