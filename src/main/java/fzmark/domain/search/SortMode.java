package fzmark.domain.search;

import fzmark.domain.bookmark.Bookmark;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Deterministic catalog orders. Every key is computed from the complete original values and the
 * exact URL is always the final tie-breaker, so equal-looking rows never swap.
 */
public enum SortMode {
  HOST("host"),
  URL("url"),
  NAME("name"),
  TAGS("tags"),
  RELEVANCE("relevance");

  private static final Comparator<Bookmark> BY_HOST =
      Comparator.comparing(bookmark -> fold(bookmark.host()));
  private static final Comparator<Bookmark> BY_URL =
      Comparator.<Bookmark, String>comparing(bookmark -> fold(bookmark.url()))
          .thenComparing(Bookmark::url);
  private static final Comparator<Bookmark> BY_NAME = Comparator.comparing(
      bookmark -> bookmark.name().map(SortMode::fold),
      SortMode.<String>presentFirst(Comparator.naturalOrder()));
  private static final Comparator<Bookmark> BY_TAGS = Comparator.comparing(
      bookmark -> sortedTags(bookmark.tags()), SortMode::compareTagLists);
  private static final Comparator<Bookmark> EXACT = Comparator.comparing(Bookmark::url);

  private final String key;

  SortMode(String key) {
    this.key = key;
  }

  /** Lowercase name used by the CLI {@code --sort} option and the TUI. */
  public String key() {
    return key;
  }

  public static Optional<SortMode> fromKey(String key) {
    for (SortMode mode : values()) {
      if (mode.key.equalsIgnoreCase(key == null ? "" : key.strip())) {
        return Optional.of(mode);
      }
    }
    return Optional.empty();
  }

  /** Comparator over bookmarks; relevance falls back to host order (scores are separate). */
  public Comparator<Bookmark> bookmarkOrder() {
    Comparator<Bookmark> order = switch (this) {
      case HOST, RELEVANCE -> BY_HOST.thenComparing(BY_URL).thenComparing(BY_NAME)
          .thenComparing(BY_TAGS);
      case URL -> BY_URL.thenComparing(BY_NAME).thenComparing(BY_TAGS);
      case NAME -> BY_NAME.thenComparing(BY_HOST).thenComparing(BY_URL).thenComparing(BY_TAGS);
      case TAGS -> BY_TAGS.thenComparing(BY_HOST).thenComparing(BY_URL).thenComparing(BY_NAME);
    };
    return order.thenComparing(EXACT);
  }

  Comparator<SearchResult> resultOrder(boolean hasQuery) {
    Comparator<SearchResult> byBookmark =
        Comparator.comparing(SearchResult::bookmark, bookmarkOrder());
    if (this == RELEVANCE && hasQuery) {
      return Comparator.comparingInt(SearchResult::score).reversed().thenComparing(byBookmark);
    }
    return byBookmark;
  }

  private static String fold(String value) {
    return value.toLowerCase(Locale.ROOT);
  }

  private static List<String> sortedTags(List<String> tags) {
    return tags.stream().map(SortMode::fold).sorted().toList();
  }

  /** Lexicographic element-wise comparison; untagged bookmarks sort last. */
  private static int compareTagLists(List<String> left, List<String> right) {
    if (left.isEmpty() || right.isEmpty()) {
      return Boolean.compare(left.isEmpty(), right.isEmpty());
    }
    for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
      int compared = left.get(i).compareTo(right.get(i));
      if (compared != 0) {
        return compared;
      }
    }
    return Integer.compare(left.size(), right.size());
  }

  private static <T> Comparator<Optional<T>> presentFirst(Comparator<T> order) {
    return (left, right) -> {
      if (left.isPresent() && right.isPresent()) {
        return order.compare(left.get(), right.get());
      }
      return Boolean.compare(left.isEmpty(), right.isEmpty());
    };
  }
}
