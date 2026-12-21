package fzmark.domain.search;

import fzmark.domain.bookmark.Bookmark;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable search index over one catalog snapshot. Folded field text is computed once per
 * snapshot; queries match the complete URL, the complete name and every tag uniformly.
 */
public final class SearchIndex {
  private final List<Entry> entries;

  private SearchIndex(List<Entry> entries) {
    this.entries = entries;
  }

  public static SearchIndex of(List<Bookmark> bookmarks) {
    return new SearchIndex(bookmarks.stream().map(Entry::of).toList());
  }

  public int size() {
    return entries.size();
  }

  public List<SearchResult> search(String query, SortMode sort) {
    return search(Query.parse(query), sort);
  }

  /**
   * Bookmarks matching every term in the requested order. Each term must match at least one
   * field; terms may match different fields. A term's score is its best field score, and term
   * scores are summed, so extra tags or repeated text never inflate relevance.
   */
  public List<SearchResult> search(Query query, SortMode sort) {
    List<SearchResult> results = new ArrayList<>();
    for (Entry entry : entries) {
      entry.match(query).ifPresent(results::add);
    }
    Map<Bookmark, SortMode.SortKeys> keys = new IdentityHashMap<>();
    for (Entry entry : entries) {
      keys.put(entry.bookmark(), entry.sortKeys());
    }
    results.sort(sort.resultOrder(!query.isEmpty(), result -> keys.get(result.bookmark())));
    return List.copyOf(results);
  }

  private record Entry(Bookmark bookmark, List<FieldRef> fields, List<FoldedText> texts,
      SortMode.SortKeys sortKeys) {
    static Entry of(Bookmark bookmark) {
      List<FieldRef> fields = new ArrayList<>();
      List<FoldedText> texts = new ArrayList<>();
      fields.add(FieldRef.URL);
      texts.add(FoldedText.of(bookmark.url()));
      bookmark.name().ifPresent(name -> {
        fields.add(FieldRef.NAME);
        texts.add(FoldedText.of(name));
      });
      for (int i = 0; i < bookmark.tags().size(); i++) {
        fields.add(FieldRef.tag(i));
        texts.add(FoldedText.of(bookmark.tags().get(i)));
      }
      return new Entry(bookmark, List.copyOf(fields), List.copyOf(texts),
          SortMode.SortKeys.of(bookmark));
    }

    Optional<SearchResult> match(Query query) {
      Highlights.Builder highlights = new Highlights.Builder();
      int total = 0;
      for (int[] term : query.terms()) {
        TermMatch best = null;
        FieldRef bestField = null;
        List<TermMatch> contiguous = new ArrayList<>();
        List<FieldRef> contiguousFields = new ArrayList<>();
        for (int i = 0; i < fields.size(); i++) {
          Optional<TermMatch> found = FuzzyMatcher.match(term, texts.get(i));
          if (found.isEmpty()) {
            continue;
          }
          TermMatch match = found.get();
          if (best == null || match.score() > best.score()) {
            best = match;
            bestField = fields.get(i);
          }
          if (match.contiguous()) {
            contiguous.add(match);
            contiguousFields.add(fields.get(i));
          }
        }
        if (best == null) {
          return Optional.empty();
        }
        total += best.score();
        // Highlight every literal occurrence; scattered subsequences only where they won.
        if (contiguous.isEmpty()) {
          highlights.add(bestField, best.offsets());
        } else {
          for (int i = 0; i < contiguous.size(); i++) {
            highlights.add(contiguousFields.get(i), contiguous.get(i).offsets());
          }
        }
      }
      return Optional.of(new SearchResult(bookmark, total, highlights.build()));
    }
  }
}
