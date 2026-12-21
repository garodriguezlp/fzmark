package fzmark.application.port;

import fzmark.domain.bookmark.Bookmark;
import java.util.List;

/**
 * Durable storage for the complete bookmark collection.
 *
 * <p>Contract for every implementation (including test fakes):
 * <ul>
 *   <li>{@link #load()} returns a fully validated snapshot or throws; it never modifies data.
 *       A missing store loads as an empty snapshot at {@link Revision#ABSENT}.</li>
 *   <li>{@link #replace} writes the complete collection only if the stored revision still equals
 *       {@code expected}; otherwise it throws {@link StoreException.Kind#CONFLICT} and leaves the
 *       store untouched. A returned snapshot means the write is durable.</li>
 * </ul>
 */
public interface BookmarkStore {
  StoreSnapshot load() throws StoreException;

  StoreSnapshot replace(List<Bookmark> bookmarks, Revision expected) throws StoreException;

  /** Creates a valid empty store if none exists; never touches an existing file. */
  void initializeIfMissing() throws StoreException;

  /** Human-readable location of the store, for status messages. */
  String location();
}
