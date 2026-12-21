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

  private static final Comparator<String> NATURAL = Comparator.naturalOrder();
  private static final Comparator<SortKeys> BY_HOST = Comparator.comparing(SortKeys::host);
  private static final Comparator<SortKeys> BY_URL = Comparator.comparing(SortKeys::foldedUrl);
  private static final Comparator<SortKeys> BY_NAME = Comparator.comparing(SortKeys::name,
      SortMode.<String>presentFirst(NATURAL));
  private static final Comparator<SortKeys> BY_TAGS =
      Comparator.comparing(SortKeys::tags, SortMode::compareTagLists);
  private static final Comparator<SortKeys> EXACT = Comparator.comparing(SortKeys::url);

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
    Comparator<SortKeys> order = keyOrder();
    return (left, right) -> order.compare(SortKeys.of(left), SortKeys.of(right));
  }

  /** Order over precomputed keys, so sorting never re-derives host, folded URL or tags. */
  Comparator<SortKeys> keyOrder() {
    Comparator<SortKeys> order = switch (this) {
      case HOST, RELEVANCE -> BY_HOST.thenComparing(BY_URL).thenComparing(BY_NAME)
          .thenComparing(BY_TAGS);
      case URL -> BY_URL.thenComparing(BY_NAME).thenComparing(BY_TAGS);
      case NAME -> BY_NAME.thenComparing(BY_HOST).thenComparing(BY_URL).thenComparing(BY_TAGS);
      case TAGS -> BY_TAGS.thenComparing(BY_HOST).thenComparing(BY_URL).thenComparing(BY_NAME);
    };
    return order.thenComparing(EXACT);
  }

  Comparator<SearchResult> resultOrder(boolean hasQuery,
      java.util.function.Function<SearchResult, SortKeys> keys) {
    Comparator<SearchResult> byBookmark = Comparator.comparing(keys, keyOrder());
    if (this == RELEVANCE && hasQuery) {
      return Comparator.comparingInt(SearchResult::score).reversed().thenComparing(byBookmark);
    }
    return byBookmark;
  }

  /** Sort keys derived once per bookmark; the exact URL is the final tie-breaker. */
  record SortKeys(String url, String host, String foldedUrl, Optional<String> name,
      List<String> tags) {
    static SortKeys of(Bookmark bookmark) {
      return new SortKeys(bookmark.url(), fold(bookmark.host()), fold(bookmark.url()),
          bookmark.name().map(SortMode::fold), sortedTags(bookmark.tags()));
    }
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
