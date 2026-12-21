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
  private static final int MAX_NAME_WIDTH = 50;

  private final int width;
  private final int nameWidth;
  private final int hostWidth;
  private final int tagsWidth;

  private RowLayout(int width, int nameWidth, int hostWidth, int tagsWidth) {
    this.width = width;
    this.nameWidth = nameWidth;
    this.hostWidth = hostWidth;
    this.tagsWidth = tagsWidth;
  }

  static RowLayout forWidth(int width) {
    int host;
    int tags;
    if (width >= 120) {
      host = 28;
      tags = 30;
    } else if (width >= 80) {
      host = 24;
      tags = 20;
    } else if (width >= 50) {
      host = 20;
      tags = 0;
    } else {
      host = 0;
      tags = 0;
    }
    int used = MARKER.length() + (host > 0 ? GAP + host : 0) + (tags > 0 ? GAP + tags : 0);
    int name = Math.max(1, Math.min(MAX_NAME_WIDTH, width - used));
    return new RowLayout(width, name, host, tags);
  }

  boolean showsHost() {
    return hostWidth > 0;
  }

  boolean showsTags() {
    return tagsWidth > 0;
  }

  int nameWidth() {
    return nameWidth;
  }

  int hostWidth() {
    return hostWidth;
  }

  int tagsWidth() {
    return tagsWidth;
  }

  Line header() {
    SpanBuilder spans = new SpanBuilder().raw(" ".repeat(MARKER.length()), Styles.PLAIN);
    spans.raw("NAME", Styles.DIM);
    if (showsHost()) {
      spans.padTo(hostColumnStart(), Styles.PLAIN).raw("HOST", Styles.DIM);
    }
    if (showsTags()) {
      spans.padTo(tagsColumnStart(), Styles.PLAIN).raw("TAGS", Styles.DIM);
    }
    return spans.line();
  }

  Line row(SearchResult result, boolean selected) {
    String url = result.bookmark().url();
    Highlights highlights = result.highlights();
    Style base = selected ? Styles.selected(Styles.PLAIN) : Styles.PLAIN;
    SpanBuilder spans = new SpanBuilder()
        .raw(selected ? MARKER : " ".repeat(MARKER.length()), selected ? Styles.ACCENT : base);
    appendName(spans, result, base);
    if (showsHost()) {
      int hostStart = authorityStart(url);
      int pathStart = WebUrl.afterAuthorityOffset(url);
      Style hostStyle = selected ? Styles.selected(Styles.HOST) : Styles.HOST;
      spans.padTo(hostColumnStart(), base);
      spans.pieces(url, DisplayText.middle(url, hostStart, pathStart, hostWidth),
          offset -> highlights.isMatched(FieldRef.URL, offset), hostStyle, Styles.MATCH);
    }
    if (showsTags()) {
      spans.padTo(tagsColumnStart(), base);
      appendTags(spans, result);
    }
    return spans.line();
  }

  private int hostColumnStart() {
    return MARKER.length() + nameWidth + GAP;
  }

  private int tagsColumnStart() {
    return MARKER.length() + nameWidth + (showsHost() ? GAP + hostWidth : 0) + GAP;
  }

  private void appendName(SpanBuilder spans, SearchResult result, Style base) {
    Highlights highlights = result.highlights();
    if (result.bookmark().name().isPresent()) {
      String name = result.bookmark().name().get();
      spans.pieces(name, DisplayText.end(name, 0, name.length(), nameWidth),
          offset -> highlights.isMatched(FieldRef.NAME, offset), Styles.BOLD, Styles.MATCH);
      return;
    }
    String url = result.bookmark().url();
    int start = showsHost() ? WebUrl.afterAuthorityOffset(url) : 0;
    if (start >= url.length()) {
      start = 0;
    }
    spans.pieces(url, DisplayText.middle(url, start, url.length(), nameWidth),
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
