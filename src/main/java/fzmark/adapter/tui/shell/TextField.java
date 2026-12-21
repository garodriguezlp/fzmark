package fzmark.adapter.tui.shell;

import dev.tamboui.style.Style;
import dev.tamboui.text.Line;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;

/**
 * Single-line text editing model with a horizontally scrolling, cell-aware viewport. Control
 * characters and line breaks are never inserted, so pasted values stay one exact line.
 */
public final class TextField {
  private final StringBuilder value = new StringBuilder();
  private int cursor;
  private int offset;

  public TextField() {}

  public TextField(String initial) {
    set(initial);
  }

  public String value() {
    return value.toString();
  }

  public boolean isEmpty() {
    return value.length() == 0;
  }

  public int cursor() {
    return cursor;
  }

  public void set(String text) {
    value.setLength(0);
    offset = 0;
    cursor = 0;
    insert(text);
  }

  public void clear() {
    set("");
  }

  /** Inserts text at the cursor, dropping line breaks and other control characters. */
  public void insert(String text) {
    if (text == null) {
      return;
    }
    StringBuilder clean = new StringBuilder(text.length());
    text.codePoints().filter(cp -> !DisplayText.isControl(cp)).forEach(clean::appendCodePoint);
    value.insert(cursor, clean);
    cursor += clean.length();
  }

  public void backspace() {
    if (cursor > 0) {
      int previous = value.offsetByCodePoints(cursor, -1);
      value.delete(previous, cursor);
      cursor = previous;
    }
  }

  public void delete() {
    if (cursor < value.length()) {
      value.delete(cursor, value.offsetByCodePoints(cursor, 1));
    }
  }

  public void left() {
    if (cursor > 0) {
      cursor = value.offsetByCodePoints(cursor, -1);
    }
  }

  public void right() {
    if (cursor < value.length()) {
      cursor = value.offsetByCodePoints(cursor, 1);
    }
  }

  public void home() {
    cursor = 0;
  }

  public void end() {
    cursor = value.length();
  }

  /** Handles cursor movement, deletion and plain typing; returns whether the key was used. */
  public boolean handleKey(KeyEvent event) {
    if (event.isKey(KeyCode.LEFT)) {
      left();
    } else if (event.isKey(KeyCode.RIGHT)) {
      right();
    } else if (event.isKey(KeyCode.HOME)) {
      home();
    } else if (event.isKey(KeyCode.END)) {
      end();
    } else if (event.isKey(KeyCode.BACKSPACE)) {
      backspace();
    } else if (event.isKey(KeyCode.DELETE)) {
      delete();
    } else if (event.code() == KeyCode.CHAR && event.isTyping()) {
      insert(event.text().isEmpty() ? new String(Character.toChars(event.codePoint()))
          : event.text());
    } else {
      return false;
    }
    return true;
  }

  /** Renders the visible window; the cursor cell is reversed when {@code focused}. */
  public Line render(int width, boolean focused, Style style) {
    int cells = Math.max(1, width);
    String text = value.toString();
    // Keep the cursor (plus its cell) inside the window.
    if (cursor < offset) {
      offset = cursor;
    }
    while (offset < cursor && DisplayText.width(text, offset, cursor) + 1 > cells) {
      offset = text.offsetByCodePoints(offset, 1);
    }
    SpanBuilder spans = new SpanBuilder();
    int position = offset;
    Style cursorStyle = style.reversed();
    while (position < text.length()) {
      int codePoint = text.codePointAt(position);
      int cellWidth = DisplayText.cellWidth(codePoint);
      if (spans.width() + cellWidth > cells) {
        break;
      }
      spans.raw(DisplayText.displayable(codePoint),
          focused && position == cursor ? cursorStyle : style);
      position += Character.charCount(codePoint);
    }
    if (focused && cursor == text.length() && spans.width() < cells) {
      spans.raw(" ", cursorStyle);
    }
    return spans.line();
  }
}
