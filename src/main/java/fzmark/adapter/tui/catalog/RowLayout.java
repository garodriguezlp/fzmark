package fzmark.adapter.tui.catalog;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;
import fzmark.adapter.tui.text.Styles;
import fzmark.domain.bookmark.WebUrl;
import fzmark.domain.search.FieldRef;
import fzmark.domain.search.Highlights;
import fzmark.domain.search.SearchResult;
import java.util.ArrayList;
import java.util.List;

/**
 * Width-aware projection of one search result onto exactly one terminal line. Columns have
 * bounded widths so no URL, name or tag list can change the row geometry; long values are
 * abbreviated with a generic middle ellipsis. The original values are never modified.
 */
final class RowLayout {
  /** Below this width the catalog shows a resize hint instead of rows. */
  static final int MIN_WIDTH = 24;
  static final String MARKER = "> ";
  private static final int GAP = 2;

  private final int width;
  private final int hostWidth;
  private final int tagsWidth;

  private RowLayout(int width, int hostWidth, int tagsWidth) {
    this.width = width;
    this.hostWidth = hostWidth;
    this.tagsWidth = tagsWidth;
  }

  static RowLayout forWidth(int width) {
    if (width >= 120) {
      return new RowLayout(width, 28, 30);
    }
    if (width >= 80) {
      return new RowLayout(width, 22, 18);
    }
    if (width >= 50) {
      return new RowLayout(width, 18, 0);
    }
    return new RowLayout(width, 0, 0);
  }

  boolean showsHost() {
    return hostWidth > 0;
  }

  boolean showsTags() {
    return tagsWidth > 0;
  }

  int mainWidth() {
    int used = MARKER.length() + (showsHost() ? hostWidth + GAP : 0)
        + (showsTags() ? tagsWidth + GAP : 0);
    return Math.max(1, width - used);
  }

  Line header() {
    SpanBuilder spans = new SpanBuilder().raw(" ".repeat(MARKER.length()), Styles.PLAIN);
    if (showsHost()) {
      spans.raw("HOST", Styles.DIM).padTo(MARKER.length() + hostWidth + GAP, Styles.PLAIN);
    }
    spans.raw(showsHost() ? "NAME / PATH" : "NAME / URL", Styles.DIM);
    if (showsTags()) {
      spans.padTo(width - tagsWidth, Styles.PLAIN).raw("TAGS", Styles.DIM);
    }
    return spans.line();
  }

  Line row(SearchResult result, boolean selected) {
    String url = result.bookmark().url();
    Highlights highlights = result.highlights();
    Style base = selected ? Styles.selected(Styles.PLAIN) : Styles.PLAIN;
    SpanBuilder spans = new SpanBuilder()
        .raw(selected ? MARKER : " ".repeat(MARKER.length()), selected ? Styles.ACCENT : base);
    int pathStart = 0;
    if (showsHost()) {
      int hostStart = authorityStart(url);
      pathStart = WebUrl.afterAuthorityOffset(url);
      Style hostStyle = selected ? Styles.selected(Styles.HOST) : Styles.HOST;
      spans.pieces(url, DisplayText.middle(url, hostStart, pathStart, hostWidth),
          offset -> highlights.isMatched(FieldRef.URL, offset), hostStyle, Styles.MATCH);
      spans.padTo(MARKER.length() + hostWidth + GAP, base);
    }
    int mainStart = spans.width();
    appendMain(spans, result, pathStart, base);
    if (showsTags()) {
      spans.padTo(mainStart + mainWidth() + GAP, base);
      appendTags(spans, result);
    }
    return spans.line();
  }

  private void appendMain(SpanBuilder spans, SearchResult result, int pathStart, Style base) {
    String url = result.bookmark().url();
    Highlights highlights = result.highlights();
    int available = mainWidth();
    int urlCells = DisplayText.width(url, pathStart, url.length());
    if (result.bookmark().name().isPresent()) {
      String name = result.bookmark().name().get();
      int nameCells = DisplayText.width(name);
      int nameBudget = nameCells + GAP + urlCells <= available ? nameCells
          : Math.min(nameCells, Math.max(1, available * 2 / 5));
      if (urlCells == 0) {
        nameBudget = Math.min(nameCells, available);
      }
      spans.pieces(name, DisplayText.end(name, 0, name.length(), nameBudget),
          offset -> highlights.isMatched(FieldRef.NAME, offset), Styles.BOLD, Styles.MATCH);
      available -= Math.min(nameCells, nameBudget) + GAP;
      if (available <= 0 || urlCells == 0) {
        return;
      }
      spans.raw("  ", base);
    }
    spans.pieces(url, DisplayText.middle(url, pathStart, url.length(), available),
        offset -> highlights.isMatched(FieldRef.URL, offset), Styles.DIM.patch(base),
        Styles.MATCH);
  }

  private void appendTags(SpanBuilder spans, SearchResult result) {
    List<String> tags = result.bookmark().tags();
    List<Integer> order = tagOrder(result);
    int used = 0;
    int shown = 0;
    for (int index : order) {
      String tag = tags.get(index);
      int cells = DisplayText.width(tag) + (shown > 0 ? 1 : 0);
      int remaining = order.size() - shown - 1;
      int reserve = remaining > 0 ? (" +" + remaining).length() : 0;
      if (used + cells + reserve > tagsWidth) {
        break;
      }
      if (shown > 0) {
        spans.raw(" ", Styles.PLAIN);
      }
      spans.range(tag, 0, tag.length(),
          offset -> result.highlights().isMatched(FieldRef.tag(index), offset), Styles.TAG,
          Styles.MATCH);
      used += cells;
      shown++;
    }
    if (shown < order.size()) {
      String more = (shown > 0 ? " " : "") + "+" + (order.size() - shown);
      boolean hiddenMatch = order.subList(shown, order.size()).stream()
          .anyMatch(index -> result.highlights().hasMatch(FieldRef.tag(index)));
      spans.raw(more, hiddenMatch ? Styles.MATCH : Styles.DIM);
    }
  }

  /** Tag indexes with matched tags first, otherwise in stored order. */
  static List<Integer> tagOrder(SearchResult result) {
    List<Integer> matched = new ArrayList<>();
    List<Integer> rest = new ArrayList<>();
    for (int i = 0; i < result.bookmark().tags().size(); i++) {
      (result.highlights().hasMatch(FieldRef.tag(i)) ? matched : rest).add(i);
    }
    matched.addAll(rest);
    return matched;
  }

  static int authorityStart(String url) {
    int schemeEnd = url.indexOf("://");
    return schemeEnd < 0 ? 0 : schemeEnd + 3;
  }
}
