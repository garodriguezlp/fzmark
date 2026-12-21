package fzmark.adapter.tui.text;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** Builds styled spans from source ranges, applying a highlight style per source offset. */
public final class SpanBuilder {
  private final List<Span> spans = new ArrayList<>();
  private int width;

  public SpanBuilder raw(String text, Style style) {
    spans.add(Span.styled(text, style));
    width += DisplayText.width(text);
    return this;
  }

  /** Appends pieces of {@code text}; offsets where {@code highlighted} is true get {@code hl}. */
  public SpanBuilder pieces(String text, List<DisplayText.Piece> pieces, IntPredicate highlighted,
      Style base, Style hl) {
    for (DisplayText.Piece piece : pieces) {
      if (piece.ellipsis()) {
        raw(DisplayText.ELLIPSIS, base.dim());
      } else {
        range(text, piece.start(), piece.end(), highlighted, base, hl);
      }
    }
    return this;
  }

  public SpanBuilder range(String text, int start, int end, IntPredicate highlighted, Style base,
      Style hl) {
    StringBuilder run = new StringBuilder();
    boolean runHighlighted = false;
    for (int i = start; i < end; ) {
      int codePoint = text.codePointAt(i);
      boolean matched = highlighted.test(i);
      if (run.length() > 0 && matched != runHighlighted) {
        raw(run.toString(), runHighlighted ? hl : base);
        run.setLength(0);
      }
      runHighlighted = matched;
      run.append(DisplayText.displayable(codePoint));
      i += Character.charCount(codePoint);
    }
    if (run.length() > 0) {
      raw(run.toString(), runHighlighted ? hl : base);
    }
    return this;
  }

  /** Pads with spaces up to {@code targetWidth} cells. */
  public SpanBuilder padTo(int targetWidth, Style style) {
    if (width < targetWidth) {
      raw(" ".repeat(targetWidth - width), style);
    }
    return this;
  }

  public int width() {
    return width;
  }

  public Line line() {
    return Line.from(List.copyOf(spans));
  }
}
