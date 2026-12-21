package fzmark.adapter.tui.details;

import static dev.tamboui.toolkit.Toolkit.richText;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.adapter.tui.shell.Page;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;
import fzmark.adapter.tui.text.Styles;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.WebUrl;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Complete bookmark: every value wrapped at the terminal width for display only, nothing capped,
 * vertically scrollable.
 */
public final class DetailsPage implements Page {
  private static final int LABEL = 11;
  private final Consumer<Bookmark> onOpen;
  private Bookmark bookmark;
  private int scrollTop;
  private int lastHeight = 10;

  public DetailsPage(Bookmark bookmark, Consumer<Bookmark> onOpen) {
    this.bookmark = Objects.requireNonNull(bookmark);
    this.onOpen = Objects.requireNonNull(onOpen);
  }

  public Bookmark bookmark() {
    return bookmark;
  }

  public void bookmark(Bookmark updated) {
    bookmark = Objects.requireNonNull(updated);
  }

  @Override
  public Optional<Bookmark> selection() {
    return Optional.of(bookmark);
  }

  @Override
  public String title() {
    return "Bookmark details";
  }

  @Override
  public String hints() {
    return "Enter open+quit  Ctrl+O open  Ctrl+Y copy URL  Ctrl+E edit  Up/Down scroll  Esc back";
  }

  @Override
  public boolean handleKey(KeyEvent event) {
    if (event.isKey(KeyCode.ENTER)) {
      onOpen.accept(bookmark);
    } else if (event.isKey(KeyCode.UP)) {
      scrollTop = Math.max(0, scrollTop - 1);
    } else if (event.isKey(KeyCode.DOWN)) {
      scrollTop++;
    } else if (event.isKey(KeyCode.PAGE_UP)) {
      scrollTop = Math.max(0, scrollTop - Math.max(1, lastHeight - 1));
    } else if (event.isKey(KeyCode.PAGE_DOWN)) {
      scrollTop += Math.max(1, lastHeight - 1);
    } else if (event.isKey(KeyCode.HOME)) {
      scrollTop = 0;
    } else {
      return false;
    }
    return true;
  }

  @Override
  public StyledElement<?> render(int width, int height) {
    return richText(Text.from(lines(width, height)));
  }

  List<Line> lines(int width, int height) {
    List<Line> all = new ArrayList<>();
    all.add(Line.from(""));
    field(all, "Name", bookmark.name().orElse("(none)"), width,
        bookmark.name().isPresent() ? Styles.BOLD : Styles.DIM);
    String authority = WebUrl.authority(bookmark.url());
    field(all, "Host", authority, width, Styles.HOST);
    field(all, "URL", bookmark.url(), width, Styles.PLAIN);
    if (bookmark.tags().isEmpty()) {
      field(all, "Tags", "(none)", width, Styles.DIM);
    } else {
      field(all, "Tags", String.join(", ", bookmark.tags()), width, Styles.TAG);
    }
    lastHeight = Math.max(1, height);
    int maxTop = Math.max(0, all.size() - height);
    scrollTop = Math.min(scrollTop, maxTop);
    return new ArrayList<>(all.subList(scrollTop, Math.min(all.size(), scrollTop + height)));
  }

  private static void field(List<Line> lines, String label, String value, int width,
      Style style) {
    int valueWidth = Math.max(1, width - LABEL);
    List<DisplayText.Piece> rows = DisplayText.wrap(value, 0, value.length(), valueWidth);
    for (int i = 0; i < rows.size(); i++) {
      lines.add(new SpanBuilder().raw(i == 0 ? " " + label : "", Styles.DIM)
          .padTo(LABEL, Styles.PLAIN)
          .pieces(value, List.of(rows.get(i)), offset -> false, style, style).line());
    }
  }
}
