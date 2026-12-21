package fzmark.domain.search;

import fzmark.domain.bookmark.Bookmark;
import java.util.Objects;

/** A bookmark that matched every query term, with its relevance score and highlights. */
public record SearchResult(Bookmark bookmark, int score, Highlights highlights) {
  public SearchResult {
    Objects.requireNonNull(bookmark);
    Objects.requireNonNull(highlights);
  }
}
