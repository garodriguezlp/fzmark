package fzmark.adapter.tui.catalog;

import static dev.tamboui.toolkit.Toolkit.richText;

import dev.tamboui.text.Line;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.adapter.tui.shell.Page;
import fzmark.adapter.tui.text.SpanBuilder;
import fzmark.adapter.tui.text.Styles;
import fzmark.domain.search.SortMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Chooses the catalog order. Enter applies the highlighted mode; Esc keeps the current one. */
public final class SortPage implements Page {
  private static final List<SortMode> MODES = List.of(SortMode.values());
  private final SortMode current;
  private final Consumer<SortMode> onChoose;
  private int index;

  public SortPage(SortMode current, Consumer<SortMode> onChoose) {
    this.current = Objects.requireNonNull(current);
    this.onChoose = Objects.requireNonNull(onChoose);
    this.index = MODES.indexOf(current);
  }

  public SortMode highlighted() {
    return MODES.get(index);
  }

  @Override
  public String title() {
    return "Sort";
  }

  @Override
  public String hints() {
    return "Up/Down choose  Enter apply  Esc back";
  }

  @Override
  public boolean handleKey(KeyEvent event) {
    if (event.isKey(KeyCode.UP)) {
      index = Math.floorMod(index - 1, MODES.size());
    } else if (event.isKey(KeyCode.DOWN)) {
      index = Math.floorMod(index + 1, MODES.size());
    } else if (event.isKey(KeyCode.ENTER)) {
      onChoose.accept(highlighted());
    } else {
      return false;
    }
    return true;
  }

  @Override
  public StyledElement<?> render(int width, int height) {
    List<Line> lines = new ArrayList<>();
    lines.add(Line.from(""));
    for (int i = 0; i < MODES.size() && lines.size() < height; i++) {
      SortMode mode = MODES.get(i);
      boolean selected = i == index;
      lines.add(new SpanBuilder()
          .raw(selected ? " > " : "   ", selected ? Styles.ACCENT : Styles.PLAIN)
          .raw(pad(mode.key(), 10), selected ? Styles.BOLD : Styles.PLAIN)
          .raw(describe(mode) + (mode == current ? "  (current)" : ""), Styles.DIM).line());
    }
    return richText(Text.from(lines.subList(0, Math.min(lines.size(), Math.max(0, height)))));
  }

  static String describe(SortMode mode) {
    return switch (mode) {
      case HOST -> "Hostname A-Z, then full URL";
      case URL -> "Full URL A-Z";
      case NAME -> "Name A-Z, unnamed last";
      case TAGS -> "Tags A-Z, untagged last";
      case RELEVANCE -> "Best match first while filtering";
    };
  }

  private static String pad(String value, int width) {
    return value + " ".repeat(Math.max(0, width - value.length()));
  }
}
