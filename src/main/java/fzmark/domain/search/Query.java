package fzmark.domain.search;

import java.util.Arrays;
import java.util.List;

/** A free-text query: whitespace-separated terms that must all match (AND across terms). */
public record Query(String text, List<int[]> terms) {
  public static final Query EMPTY = new Query("", List.of());

  public static Query parse(String text) {
    if (text == null || text.isBlank()) {
      return EMPTY;
    }
    List<int[]> terms = Arrays.stream(text.strip().split("[\\s\\p{javaWhitespace}\\p{Zs}]+"))
        .map(term -> term.codePoints().map(FoldedText::fold).toArray())
        .toList();
    return new Query(text, terms);
  }

  public boolean isEmpty() {
    return terms.isEmpty();
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Query query && query.text.strip().equals(text.strip());
  }

  @Override
  public int hashCode() {
    return text.strip().hashCode();
  }

  @Override
  public String toString() {
    return "Query[" + terms.size() + " terms]";
  }
}
