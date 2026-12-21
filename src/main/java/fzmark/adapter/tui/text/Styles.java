package fzmark.adapter.tui.text;

import dev.tamboui.style.Color;
import dev.tamboui.style.Style;

/** Shared terminal styles. Colors are never the only signal; markers and text carry meaning. */
public final class Styles {
  public static final Style PLAIN = Style.create();
  public static final Style BOLD = Style.create().bold();
  public static final Style ACCENT = Style.create().fg(Color.LIGHT_CYAN).bold();
  public static final Style DIM = Style.create().fg(Color.GRAY);
  public static final Style HOST = Style.create().fg(Color.LIGHT_BLUE);
  public static final Style TAG = Style.create().fg(Color.LIGHT_MAGENTA);
  public static final Style MATCH = Style.create().fg(Color.LIGHT_YELLOW).bold().underlined();
  public static final Style ERROR = Style.create().fg(Color.LIGHT_RED).bold();
  public static final Style WARNING = Style.create().fg(Color.LIGHT_YELLOW);

  private Styles() {}

  /** {@code base} emphasised for the selected row. */
  public static Style selected(Style base) {
    return base.bold();
  }
}
