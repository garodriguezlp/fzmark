package fzmark.application.port;

import fzmark.domain.bookmark.Bookmark;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A complete, validated view of the store at one revision.
 *
 * @param readOnlyReason set when the data can be read but must not be rewritten (for example,
 *     the file has fields this version would drop)
 */
public record StoreSnapshot(List<Bookmark> bookmarks, Revision revision,
    Optional<String> readOnlyReason) {
  public StoreSnapshot {
    bookmarks = List.copyOf(bookmarks);
    Objects.requireNonNull(revision);
    Objects.requireNonNull(readOnlyReason);
  }

  public static StoreSnapshot writable(List<Bookmark> bookmarks, Revision revision) {
    return new StoreSnapshot(bookmarks, revision, Optional.empty());
  }
}
