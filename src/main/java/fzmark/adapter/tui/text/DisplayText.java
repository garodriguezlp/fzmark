package fzmark.adapter.tui.text;

import dev.tamboui.text.CharWidth;
import java.util.ArrayList;
import java.util.List;

/**
 * Terminal-cell-aware measuring, abbreviation and wrapping of display strings. Every operation
 * returns ranges into the original string, so callers keep exact source offsets for
 * highlighting and never alter the underlying values.
 */
public final class DisplayText {
  public static final String ELLIPSIS = "\u2026";

  private DisplayText() {}

  /** A source range {@code [start, end)} or, when {@code ellipsis}, a one-cell ellipsis. */
  public record Piece(int start, int end, boolean ellipsis) {
    static Piece text(int start, int end) {
      return new Piece(start, end, false);
    }

    static Piece dots() {
      return new Piece(0, 0, true);
    }
  }

  public static int width(String text) {
    return width(text, 0, text.length());
  }

  public static int width(String text, int start, int end) {
    int width = 0;
    for (int i = start; i < end; ) {
      int codePoint = text.codePointAt(i);
      width += cellWidth(codePoint);
      i += Character.charCount(codePoint);
    }
    return width;
  }

  /** Width of one code point; control characters render as a one-cell replacement. */
  public static int cellWidth(int codePoint) {
    return isControl(codePoint) ? 1 : Math.max(0, CharWidth.of(codePoint));
  }

  public static boolean isControl(int codePoint) {
    int type = Character.getType(codePoint);
    return Character.isISOControl(codePoint) || type == Character.LINE_SEPARATOR
        || type == Character.PARAGRAPH_SEPARATOR;
  }

  /** The code point as safe display text (control characters become a visible marker). */
  public static String displayable(int codePoint) {
    return isControl(codePoint) ? "\ufffd" : new String(Character.toChars(codePoint));
  }

  /**
   * Fits {@code [start, end)} of {@code text} into {@code maxWidth} cells with a middle ellipsis,
   * keeping roughly 40% for the prefix and 60% for the more distinctive suffix.
   */
  public static List<Piece> middle(String text, int start, int end, int maxWidth) {
    if (maxWidth <= 0) {
      return List.of();
    }
    if (width(text, start, end) <= maxWidth) {
      return List.of(Piece.text(start, end));
    }
    if (maxWidth == 1) {
      return List.of(Piece.dots());
    }
    int budget = maxWidth - 1;
    int suffixBudget = budget - budget * 2 / 5;
    int suffixStart = end;
    int used = 0;
    while (suffixStart > start) {
      int codePoint = text.codePointBefore(suffixStart);
      int width = cellWidth(codePoint);
      if (used + width > suffixBudget) {
        break;
      }
      used += width;
      suffixStart -= Character.charCount(codePoint);
    }
    int prefixBudget = budget - used;
    int prefixEnd = start;
    int prefixUsed = 0;
    while (prefixEnd < suffixStart) {
      int codePoint = text.codePointAt(prefixEnd);
      int width = cellWidth(codePoint);
      if (prefixUsed + width > prefixBudget) {
        break;
      }
      prefixUsed += width;
      prefixEnd += Character.charCount(codePoint);
    }
    List<Piece> pieces = new ArrayList<>(3);
    if (prefixEnd > start) {
      pieces.add(Piece.text(start, prefixEnd));
    }
    pieces.add(Piece.dots());
    if (suffixStart < end) {
      pieces.add(Piece.text(suffixStart, end));
    }
    return pieces;
  }

  /** Fits {@code [start, end)} into {@code maxWidth} cells, ending with an ellipsis if cut. */
  public static List<Piece> end(String text, int start, int end, int maxWidth) {
    if (maxWidth <= 0) {
      return List.of();
    }
    if (width(text, start, end) <= maxWidth) {
      return List.of(Piece.text(start, end));
    }
    int cut = advance(text, start, end, maxWidth - 1);
    return cut > start ? List.of(Piece.text(start, cut), Piece.dots()) : List.of(Piece.dots());
  }

  /** Splits {@code [start, end)} into lines of at most {@code width} cells (character wrap). */
  public static List<Piece> wrap(String text, int start, int end, int width) {
    List<Piece> lines = new ArrayList<>();
    int lineWidth = Math.max(1, width);
    int position = start;
    while (position < end) {
      int next = advance(text, position, end, lineWidth);
      if (next == position) {
        next = position + Character.charCount(text.codePointAt(position));
      }
      lines.add(Piece.text(position, next));
      position = next;
    }
    if (lines.isEmpty()) {
      lines.add(Piece.text(start, start));
    }
    return lines;
  }

  /** Total cells of a piece list. */
  public static int width(String text, List<Piece> pieces) {
    int width = 0;
    for (Piece piece : pieces) {
      width += piece.ellipsis() ? 1 : width(text, piece.start(), piece.end());
    }
    return width;
  }

  /** The furthest index from {@code start} whose text fits {@code maxWidth} cells. */
  static int advance(String text, int start, int end, int maxWidth) {
    int used = 0;
    int position = start;
    while (position < end) {
      int codePoint = text.codePointAt(position);
      int width = cellWidth(codePoint);
      if (used + width > maxWidth) {
        break;
      }
      used += width;
      position += Character.charCount(codePoint);
    }
    return position;
  }
}
