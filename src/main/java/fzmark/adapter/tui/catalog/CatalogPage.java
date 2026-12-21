package fzmark.adapter.tui.catalog;

import static dev.tamboui.toolkit.Toolkit.richText;

import dev.tamboui.text.Line;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.adapter.tui.shell.Page;
import fzmark.adapter.tui.shell.TextField;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;
import fzmark.adapter.tui.text.Styles;
import fzmark.application.Catalog;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkKey;
import fzmark.domain.search.FieldRef;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Root page: fixed filter, one-line rows and a compact preview of the selection. Filtering runs
 * in memory on every keystroke; the selected bookmark is kept across query, sort, resize and
 * reload whenever it is still visible.
 */
public final class CatalogPage implements Page {
  private static final int PREVIEW_URL_LINES = 3;

  private final TextField filter;
  private final Consumer<Bookmark> onOpen;
  private Catalog catalog;
  private String loadError;
  private boolean loading = true;
  private SortMode sort = SortMode.HOST;
  private List<SearchResult> results = List.of();
  private BookmarkKey selectedKey;
  private int selectedIndex;
  private int scrollTop;
  private int lastListHeight = 10;

  public CatalogPage(String initialQuery, Consumer<Bookmark> onOpen) {
    this.filter = new TextField(initialQuery == null ? "" : initialQuery);
    this.onOpen = Objects.requireNonNull(onOpen);
  }

  // ---- state ----

  public void loading() {
    loading = true;
  }

  /** Shows a freshly loaded catalog, optionally selecting {@code select}. */
  public void loaded(Catalog loaded, Optional<BookmarkKey> select) {
    catalog = Objects.requireNonNull(loaded);
    loadError = null;
    loading = false;
    select.ifPresent(key -> selectedKey = key);
    refreshResults();
  }

  /** Records a load failure; an already shown catalog stays visible but stale. */
  public void failed(String message) {
    loadError = message;
    loading = false;
  }

  public Optional<Catalog> catalog() {
    return Optional.ofNullable(catalog);
  }

  public Optional<String> loadError() {
    return Optional.ofNullable(loadError);
  }

  /** Whether edits are allowed: a fresh catalog is loaded and the store is not read-only. */
  public boolean writable() {
    return catalog != null && loadError == null && catalog.readOnlyReason().isEmpty();
  }

  public SortMode sort() {
    return sort;
  }

  public void sort(SortMode mode) {
    sort = Objects.requireNonNull(mode);
    refreshResults();
  }

  public String query() {
    return filter.value();
  }

  public List<SearchResult> results() {
    return results;
  }

  @Override
  public Optional<Bookmark> selection() {
    if (results.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(results.get(selectedIndex).bookmark());
  }

  public Optional<SearchResult> selectedResult() {
    return results.isEmpty() ? Optional.empty() : Optional.of(results.get(selectedIndex));
  }

  private void refreshResults() {
    refreshResults(false);
  }

  private void refreshResults(boolean resetOnMiss) {
    if (catalog == null) {
      results = List.of();
      return;
    }
    results = catalog.search(filter.value(), sort);
    int found = -1;
    if (selectedKey != null) {
      for (int i = 0; i < results.size(); i++) {
        if (results.get(i).bookmark().key().equals(selectedKey)) {
          found = i;
          break;
        }
      }
    }
    // Keep the old position (nearest sensible row) when the selection disappeared by deletion;
    // a new query starts at the best match.
    if (found >= 0) {
      selectedIndex = found;
    } else if (resetOnMiss) {
      selectedIndex = 0;
      scrollTop = 0;
    } else {
      selectedIndex = Math.min(selectedIndex, Math.max(0, results.size() - 1));
    }
    rememberSelection();
  }

  /** Keeps the selected bookmark while it still matches; otherwise selects the first match. */
  private void filterChanged() {
    refreshResults(true);
  }

  private void rememberSelection() {
    selectedKey = results.isEmpty() ? null : results.get(selectedIndex).bookmark().key();
  }

  private void move(int delta) {
    if (results.isEmpty()) {
      return;
    }
    selectedIndex = Math.max(0, Math.min(results.size() - 1, selectedIndex + delta));
    rememberSelection();
  }

  // ---- page contract ----

  @Override
  public String title() {
    return "Bookmarks";
  }

  @Override
  public String headerDetail() {
    if (catalog == null) {
      return loading ? "loading" : "unavailable";
    }
    String counts = filter.isEmpty() ? String.valueOf(catalog.size())
        : results.size() + "/" + catalog.size();
    String state = catalog.readOnlyReason().isPresent() ? "  read-only"
        : loadError != null ? "  stale" : "";
    return counts + "  sort " + sort.key() + state;
  }

  @Override
  public String hints() {
    if (catalog == null) {
      return "Ctrl+R retry  /json edit file  Ctrl+X quit";
    }
    if (results.isEmpty()) {
      return (filter.isEmpty() ? "" : "Esc clear  F2 commands  ") + "Ctrl+N add  Ctrl+X quit";
    }
    return "Enter open+quit  Ctrl+O open  Ctrl+L info  Ctrl+N add  Ctrl+E edit  Ctrl+Y copy  "
        + (filter.isEmpty() ? "/ commands" : "F2 commands  Esc clear") + "  Ctrl+X quit";
  }

  @Override
  public TextField input() {
    return filter;
  }

  @Override
  public boolean capturesSlash() {
    return !filter.isEmpty();
  }

  @Override
  public boolean onEscape() {
    if (filter.isEmpty()) {
      return false;
    }
    filter.clear();
    filterChanged();
    return true;
  }

  @Override
  public boolean handleKey(KeyEvent event) {
    if (event.isKey(KeyCode.UP)) {
      move(-1);
    } else if (event.isKey(KeyCode.DOWN)) {
      move(1);
    } else if (event.isKey(KeyCode.PAGE_UP)) {
      move(-Math.max(1, lastListHeight - 1));
    } else if (event.isKey(KeyCode.PAGE_DOWN)) {
      move(Math.max(1, lastListHeight - 1));
    } else if (event.isKey(KeyCode.ENTER)) {
      selection().ifPresent(onOpen);
    } else if (!event.hasCtrl() && !event.hasAlt() && filter.handleKey(event)) {
      filterChanged();
    } else {
      return false;
    }
    return true;
  }

  @Override
  public boolean handlePaste(String text) {
    filter.insert(singleLine(text));
    filterChanged();
    return true;
  }

  static String singleLine(String text) {
    StringBuilder out = new StringBuilder(text.length());
    text.codePoints().forEach(cp -> {
      if (cp == '\r' || cp == '\n' || cp == '\t') {
        out.append(' ');
      } else if (!Character.isISOControl(cp)) {
        out.appendCodePoint(cp);
      }
    });
    return out.toString().strip();
  }

  // ---- rendering ----

  @Override
  public StyledElement<?> render(int width, int height) {
    return richText(Text.from(lines(width, height)));
  }

  List<Line> lines(int width, int height) {
    List<Line> lines = new ArrayList<>();
    if (height <= 0) {
      return lines;
    }
    if (width < RowLayout.MIN_WIDTH) {
      lines.add(message("Terminal too narrow; widen it to at least "
          + RowLayout.MIN_WIDTH + " columns.", width, Styles.WARNING));
      return lines;
    }
    if (catalog == null) {
      if (loading) {
        lines.add(message("Loading bookmarks...", width, Styles.DIM));
      } else {
        lines.add(message("Could not read bookmarks.", width, Styles.ERROR));
        addWrapped(lines, loadError == null ? "" : loadError, width, height - 2, Styles.PLAIN);
        lines.add(message("Fix the file with /json (or fzmark edit-file), then press Ctrl+R.",
            width, Styles.DIM));
      }
      return fit(lines, height);
    }
    catalog.readOnlyReason().ifPresent(reason -> lines.add(
        message("Read-only: " + reason, width, Styles.WARNING)));
    if (catalog.size() == 0) {
      lines.add(message("No bookmarks yet. Press Ctrl+N or type /add to add one.", width,
          Styles.DIM));
      return fit(lines, height);
    }
    if (results.isEmpty()) {
      lines.add(message("No bookmarks match \"" + filter.value() + "\".", width, Styles.DIM));
      return fit(lines, height);
    }
    RowLayout layout = RowLayout.forWidth(width);
    List<Line> preview = preview(width);
    int listSpace = height - lines.size() - 1;
    boolean showPreview = !preview.isEmpty() && listSpace - preview.size() - 1
        >= (width >= 80 ? 5 : 10);
    int listHeight = Math.max(1, listSpace - (showPreview ? preview.size() + 1 : 0));
    lastListHeight = listHeight;
    if (height - lines.size() >= 2) {
      lines.add(layout.header());
    }
    if (selectedIndex < scrollTop) {
      scrollTop = selectedIndex;
    } else if (selectedIndex >= scrollTop + listHeight) {
      scrollTop = selectedIndex - listHeight + 1;
    }
    scrollTop = Math.max(0, Math.min(scrollTop, Math.max(0, results.size() - listHeight)));
    for (int i = scrollTop; i < Math.min(results.size(), scrollTop + listHeight); i++) {
      lines.add(layout.row(results.get(i), i == selectedIndex));
    }
    if (showPreview) {
      while (lines.size() < height - preview.size() - 1) {
        lines.add(Line.from(""));
      }
      lines.add(new SpanBuilder().raw("\u2500".repeat(Math.max(0, width)), Styles.DIM).line());
      lines.addAll(preview);
    }
    return fit(lines, height);
  }

  /** Compact preview of the selection: complete name, wrapped URL (capped) and all tags. */
  private List<Line> preview(int width) {
    Optional<SearchResult> selected = selectedResult();
    if (selected.isEmpty() || width < 50) {
      return List.of();
    }
    SearchResult result = selected.get();
    Bookmark bookmark = result.bookmark();
    int label = 7;
    int valueWidth = width - label - 1;
    List<Line> lines = new ArrayList<>();
    bookmark.name().ifPresent(name -> lines.add(labelled("Name", label)
        .pieces(name, DisplayText.end(name, 0, name.length(), valueWidth),
            offset -> result.highlights().isMatched(FieldRef.NAME, offset), Styles.BOLD,
            Styles.MATCH).line()));
    String url = bookmark.url();
    List<DisplayText.Piece> rows = DisplayText.wrap(url, 0, url.length(), valueWidth);
    boolean[] shownUrl = new boolean[url.length() + 1];
    for (int i = 0; i < Math.min(rows.size(), PREVIEW_URL_LINES); i++) {
      DisplayText.Piece row = rows.get(i);
      List<DisplayText.Piece> pieces = i == PREVIEW_URL_LINES - 1 && rows.size() > PREVIEW_URL_LINES
          ? DisplayText.middle(url, row.start(), url.length(), valueWidth) : List.of(row);
      for (DisplayText.Piece piece : pieces) {
        if (!piece.ellipsis()) {
          java.util.Arrays.fill(shownUrl, piece.start(), piece.end(), true);
        }
      }
      lines.add(labelled(i == 0 ? "URL" : "", label).pieces(url, pieces,
          offset -> result.highlights().isMatched(FieldRef.URL, offset), Styles.PLAIN,
          Styles.MATCH).line());
    }
    if (hiddenUrlMatch(url, shownUrl, result)) {
      lines.add(labelled("", label).raw("match in the omitted part of the URL (see details)",
          Styles.MATCH).line());
    }
    if (!bookmark.tags().isEmpty()) {
      SpanBuilder tags = labelled("Tags", label);
      List<Integer> order = RowLayout.tagOrder(result);
      for (int i = 0; i < order.size(); i++) {
        int index = order.get(i);
        String tag = bookmark.tags().get(index);
        if (tags.width() + DisplayText.width(tag) + 2 > width) {
          tags.raw("+" + (order.size() - i), Styles.DIM);
          break;
        }
        tags.range(tag, 0, tag.length(),
            offset -> result.highlights().isMatched(FieldRef.tag(index), offset), Styles.TAG,
            Styles.MATCH);
        if (i < order.size() - 1) {
          tags.raw(", ", Styles.DIM);
        }
      }
      lines.add(tags.line());
    }
    return lines;
  }

  private static boolean hiddenUrlMatch(String url, boolean[] shown, SearchResult result) {
    for (int offset = 0; offset < url.length(); offset++) {
      if (!shown[offset] && result.highlights().isMatched(FieldRef.URL, offset)) {
        return true;
      }
    }
    return false;
  }

  private static SpanBuilder labelled(String label, int width) {
    return new SpanBuilder().raw(" " + label, Styles.DIM).padTo(width, Styles.PLAIN);
  }

  private static Line message(String text, int width, dev.tamboui.style.Style style) {
    String value = " " + text;
    return new SpanBuilder().pieces(value, DisplayText.end(value, 0, value.length(), width),
        offset -> false, style, style).line();
  }

  private static void addWrapped(List<Line> lines, String text, int width, int maxLines,
      dev.tamboui.style.Style style) {
    String value = singleLine(text);
    List<DisplayText.Piece> rows = DisplayText.wrap(value, 0, value.length(), width - 1);
    for (int i = 0; i < Math.min(rows.size(), Math.max(1, maxLines)); i++) {
      lines.add(new SpanBuilder().raw(" ", style)
          .pieces(value, List.of(rows.get(i)), offset -> false, style, style).line());
    }
  }

  private static List<Line> fit(List<Line> lines, int height) {
    return lines.size() <= height ? lines : new ArrayList<>(lines.subList(0, height));
  }
}
