package fzmark.adapter.tui.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.Styles;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.search.SearchIndex;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.util.List;
import org.junit.jupiter.api.Test;

class RowLayoutTest {
  @Test
  void ordersColumnsAsNameHostTags() {
    RowLayout layout = RowLayout.forWidth(120);
    String header = plain(layout.header());
    int namePos = header.indexOf("NAME");
    int hostPos = header.indexOf("HOST");
    int tagsPos = header.indexOf("TAGS");
    assertTrue(namePos >= 0 && hostPos > namePos && tagsPos > hostPos, header);
  }

  @Test
  void showsNameHostAndTagsWithoutUrlPathForNamedBookmark() {
    Bookmark bookmark = Bookmark.fromInput(
        "https://portal.example.com/resources/teams/engineering/architecture/v2",
        "Architecture Guide",
        List.of("docs", "work"));
    SearchResult result = firstResult(bookmark, "");

    Line row = RowLayout.forWidth(120).row(result, false);
    String text = plain(row);
    assertTrue(text.contains("Architecture Guide"), text);
    assertTrue(text.contains("portal.example.com"), text);
    assertTrue(text.contains("docs work"), text);
    assertFalse(text.contains("/resources/"), text);
    assertTrue(DisplayText.width(text) <= 120);
  }

  @Test
  void fallsBackToAbbreviatedPathForUnnamedBookmark() {
    Bookmark bookmark = Bookmark.fromInput(
        "https://portal.example.com/reference/archive/records/a4f8d19b",
        null,
        List.of("archive"));
    SearchResult result = firstResult(bookmark, "");

    String text = plain(RowLayout.forWidth(100).row(result, false));
    assertTrue(text.contains("/reference/archive/records/a4f8d19b"), text);
    assertTrue(text.contains("portal.example.com"), text);
    assertTrue(text.contains("archive"), text);
  }

  @Test
  void preservesMatchHighlightingAcrossNameHostAndTags() {
    Bookmark bookmark = Bookmark.fromInput(
        "https://portal.example.com/deep/path",
        "Architecture",
        List.of("reference"));
    SearchResult result = firstResult(bookmark, "arch portal ref");

    Line row = RowLayout.forWidth(120).row(result, true);
    assertTrue(row.spans().stream().anyMatch(span -> span.style().equals(Styles.MATCH)));
    assertTrue(DisplayText.width(plain(row)) <= 120);
  }

  @Test
  void boundsColumnsOnWideTerminals() {
    RowLayout wide = RowLayout.forWidth(220);
    assertEquals(50, wide.nameWidth());
    assertEquals(28, wide.hostWidth());
    assertEquals(30, wide.tagsWidth());
  }

  @Test
  void dropsTagsThenHostOnNarrowTerminals() {
    RowLayout mediumNarrow = RowLayout.forWidth(60);
    assertTrue(mediumNarrow.showsHost());
    assertFalse(mediumNarrow.showsTags());
    String header60 = plain(mediumNarrow.header());
    assertTrue(header60.contains("NAME") && header60.contains("HOST"));
    assertFalse(header60.contains("TAGS"));

    RowLayout tiny = RowLayout.forWidth(40);
    assertFalse(tiny.showsHost());
    assertFalse(tiny.showsTags());
    String header40 = plain(tiny.header());
    assertTrue(header40.contains("NAME"));
    assertFalse(header40.contains("HOST"));
  }

  private static SearchResult firstResult(Bookmark bookmark, String query) {
    return SearchIndex.of(List.of(bookmark)).search(query, SortMode.HOST).get(0);
  }

  private static String plain(Line line) {
    StringBuilder out = new StringBuilder();
    for (Span span : line.spans()) {
      out.append(span.content());
    }
    return out.toString();
  }
}
