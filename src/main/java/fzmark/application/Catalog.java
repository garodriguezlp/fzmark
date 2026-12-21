package fzmark.application;

import fzmark.application.port.Revision;
import fzmark.application.port.StoreSnapshot;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkKey;
import fzmark.domain.search.SearchIndex;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** An immutable loaded catalog: bookmarks at one revision plus its search index. */
public final class Catalog {
  private final StoreSnapshot snapshot;
  private final SearchIndex index;
  private final Map<BookmarkKey, Bookmark> byKey;

  Catalog(StoreSnapshot snapshot) {
    this.snapshot = snapshot;
    this.index = SearchIndex.of(snapshot.bookmarks());
    Map<BookmarkKey, Bookmark> keys = new LinkedHashMap<>();
    snapshot.bookmarks().forEach(bookmark -> keys.put(bookmark.key(), bookmark));
    this.byKey = Map.copyOf(keys);
  }

  public List<Bookmark> bookmarks() {
    return snapshot.bookmarks();
  }

  public int size() {
    return snapshot.bookmarks().size();
  }

  public Revision revision() {
    return snapshot.revision();
  }

  /** Why the catalog must not be modified, if it must not. */
  public Optional<String> readOnlyReason() {
    return snapshot.readOnlyReason();
  }

  public Optional<Bookmark> find(BookmarkKey key) {
    return Optional.ofNullable(byKey.get(key));
  }

  public List<SearchResult> search(String query, SortMode sort) {
    return index.search(query, sort);
  }

  /** Every distinct tag in the catalog (first spelling wins), sorted case-insensitively. */
  public List<String> knownTags() {
    Map<String, String> tags = new TreeMap<>();
    for (Bookmark bookmark : snapshot.bookmarks()) {
      bookmark.tags().forEach(tag -> tags.putIfAbsent(tag.toLowerCase(Locale.ROOT), tag));
    }
    return List.copyOf(tags.values());
  }
}
