package fzmark.adapter.tui.shell;

import static dev.tamboui.toolkit.Toolkit.column;
import static dev.tamboui.toolkit.Toolkit.panel;
import static dev.tamboui.toolkit.Toolkit.richText;
import static dev.tamboui.toolkit.Toolkit.text;

import dev.tamboui.layout.Rect;
import dev.tamboui.style.Color;
import dev.tamboui.style.Style;
import dev.tamboui.terminal.Frame;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.element.RenderContext;
import dev.tamboui.toolkit.element.Size;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.toolkit.event.EventResult;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import dev.tamboui.tui.event.PasteEvent;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders the shell chrome around the active page and routes keys and paste.
 *
 * <p>Key routing order: Ctrl+C; an open confirmation; registered {@code Ctrl+<letter>}
 * shortcuts; command entry; the active page (except a command-starting {@code /}); then shell
 * fallbacks ({@code /} or F2 to open commands, Esc to clear or go back).
 */
public final class ShellView {
  static final Style ACCENT = Style.create().fg(Color.LIGHT_CYAN).bold();
  static final Style DIM = Style.create().fg(Color.GRAY);
  private static final int MAX_SUGGESTIONS = 8;

  private ShellView() {}

  public static Element render(Shell shell) {
    return new ShellLayout(shell).id("main").focusable()
        .onKeyEvent(event -> {
          // Claim every key so toolkit defaults (for example quit bindings) never fire.
          handleKey(event, shell);
          return EventResult.HANDLED;
        });
  }

  static Element layout(Shell shell, int width, int height) {
    Page page = shell.activePage();
    List<Element> rows = new ArrayList<>();
    rows.add(richText(Text.from(header(page, width))).length(1));
    int chrome = 1;
    if (shell.updateNotice() != null) {
      boolean compact = height < 16;
      Element notice = updateBanner(shell.updateNotice(), width, compact);
      rows.add(notice);
      chrome += compact ? 1 : 3;
    }
    Element inputLine = inputLine(shell, page, width);
    if (inputLine != null) {
      rows.add(inputLine);
      chrome += 1;
    }
    List<Element> suggestions = suggestions(shell, width);
    chrome += suggestions.size() + 2;
    int bodyHeight = Math.max(0, height - chrome);
    rows.add(page.render(width, bodyHeight).length(bodyHeight));
    rows.addAll(suggestions);
    rows.add(statusLine(shell, width).length(1));
    rows.add(richText(Text.from(fit(" " + hints(shell, page), width, DIM))).length(1));
    return column(rows.toArray(Element[]::new));
  }

  private static Element updateBanner(String message, int width, boolean compact) {
    Style badge = Style.create().fg(Color.BRIGHT_WHITE).bg(Color.indexed(22)).bold();
    int innerWidth = Math.max(0, compact ? width : width - 2);
    StyledElement<?> notice = richText(Text.from(
        fit(" \u2605 " + message + " \u2605 ", innerWidth, badge)));
    return compact ? notice.length(1)
        : panel(notice).rounded().borderColor(Color.LIGHT_GREEN).length(3);
  }

  private static dev.tamboui.text.Line header(Page page, int width) {
    String left = " fzmark  " + page.title();
    String right = page.headerDetail() + " ";
    SpanBuilder spans = new SpanBuilder().raw(" fzmark", ACCENT)
        .raw("  " + page.title(), Style.create().bold());
    int gap = width - DisplayText.width(left) - DisplayText.width(right);
    if (gap >= 1) {
      spans.raw(" ".repeat(gap), Style.create()).raw(right, DIM);
    }
    return spans.line();
  }

  private static Element inputLine(Shell shell, Page page, int width) {
    if (shell.commandMode()) {
      String label = " Command > /";
      return richText(Text.from(withField(label, shell.commandInput(), width, ACCENT))).length(1);
    }
    TextField input = page.input();
    if (input == null) {
      return null;
    }
    String label = " " + page.inputLabel() + " > ";
    return richText(Text.from(withField(label, input, width, ACCENT))).length(1);
  }

  private static dev.tamboui.text.Line withField(String label, TextField field, int width,
      Style labelStyle) {
    SpanBuilder spans = new SpanBuilder().raw(label, labelStyle);
    int fieldWidth = Math.max(1, width - DisplayText.width(label) - 1);
    dev.tamboui.text.Line line = field.render(fieldWidth, true, Style.create().fg(Color.WHITE));
    List<dev.tamboui.text.Span> all = new ArrayList<>(spans.line().spans());
    all.addAll(line.spans());
    return dev.tamboui.text.Line.from(all);
  }

  private static List<Element> suggestions(Shell shell, int width) {
    if (!shell.commandMode()) {
      return List.of();
    }
    List<ShellCommand> commands = shell.suggestions();
    List<Element> rows = new ArrayList<>();
    if (commands.isEmpty()) {
      rows.add(text(" No matching commands.").fg(Color.GRAY).length(1));
      return rows;
    }
    int nameWidth = commands.stream().mapToInt(c -> c.name().length()).max().orElse(0);
    int selected = Math.min(shell.suggestionIndex(), commands.size() - 1);
    int first = Math.max(0, Math.min(selected - MAX_SUGGESTIONS + 1,
        commands.size() - MAX_SUGGESTIONS));
    for (int i = first; i < Math.min(commands.size(), first + MAX_SUGGESTIONS); i++) {
      ShellCommand command = commands.get(i);
      boolean current = i == selected;
      Style style = current ? ACCENT : Style.create();
      String row = (current ? " > /" : "   /") + pad(command.name(), nameWidth) + "  "
          + pad(command.shortcutLabel(), 6) + "  " + command.description();
      rows.add(richText(Text.from(fit(row, width, style))).length(1));
    }
    return rows;
  }

  private static StyledElement<?> statusLine(Shell shell, int width) {
    Shell.Confirmation confirmation = shell.confirmation();
    if (confirmation != null) {
      String keys = confirmation.dangerous() ? "  [y] confirm  [Enter/Esc/n] cancel"
          : "  [Enter/y] confirm  [Esc/n] cancel";
      Style style = Style.create().fg(confirmation.dangerous() ? Color.LIGHT_RED
          : Color.LIGHT_YELLOW).bold();
      return richText(Text.from(new SpanBuilder().raw(" " + confirmation.prompt(), style)
          .raw(keys, Style.create()).line()));
    }
    Shell.Status status = shell.status();
    if (status == null) {
      return text("");
    }
    Color color = switch (status.kind()) {
      case SUCCESS -> Color.LIGHT_GREEN;
      case ERROR -> Color.LIGHT_RED;
      case INFO -> Color.LIGHT_YELLOW;
    };
    return richText(Text.from(fit(" " + status.message(), width, Style.create().fg(color))));
  }

  private static String hints(Shell shell, Page page) {
    if (shell.confirmation() != null) {
      return "";
    }
    if (shell.commandMode()) {
      return "Up/Down select  Tab complete  Enter run  Esc cancel";
    }
    return page.hints();
  }

  private static dev.tamboui.text.Line fit(String value, int width, Style style) {
    return new SpanBuilder().pieces(value, DisplayText.end(value, 0, value.length(),
        Math.max(0, width)), offset -> false, style, style).line();
  }

  private static String pad(String value, int width) {
    return value + " ".repeat(Math.max(0, width - value.length()));
  }

  /** Returns the registered shortcut letter for a plain {@code Ctrl+<letter>} chord. */
  static char shortcutKey(KeyEvent event, Shell shell) {
    if (!event.hasCtrl() || event.hasAlt() || event.isTyping() || event.code() != KeyCode.CHAR) {
      return ShellCommand.NO_SHORTCUT;
    }
    for (ShellCommand command : shell.shortcutCommands()) {
      if (event.isCharIgnoreCase(command.shortcut())) {
        return command.shortcut();
      }
    }
    return ShellCommand.NO_SHORTCUT;
  }

  public static EventResult handleKey(KeyEvent event, Shell shell) {
    if (shell.quitRequested()) {
      return EventResult.HANDLED;
    }
    if (!event.isPressOrRepeat()) {
      return EventResult.UNHANDLED;
    }
    if (event.isCtrlC()) {
      shell.cancelCommand();
      shell.requestQuit();
      return EventResult.HANDLED;
    }
    if (shell.confirmation() != null) {
      handleConfirmation(event, shell);
      return EventResult.HANDLED;
    }
    char shortcut = shortcutKey(event, shell);
    if (shortcut != ShellCommand.NO_SHORTCUT) {
      shell.runShortcut(shortcut);
      return EventResult.HANDLED;
    }
    if (shell.commandMode()) {
      return handleCommandKey(event, shell);
    }
    Page page = shell.activePage();
    boolean plainSlash = event.code() == KeyCode.CHAR && event.isTyping()
        && !event.hasNonShiftModifier() && event.codePoint() == '/';
    if (plainSlash && !page.capturesSlash()) {
      shell.startCommand();
      return EventResult.HANDLED;
    }
    if (page.handleKey(event)) {
      return EventResult.HANDLED;
    }
    if (event.isKey(KeyCode.F2)) {
      shell.startCommand();
    } else if (event.isKey(KeyCode.ESCAPE)) {
      if (!page.onEscape()) {
        shell.back();
      }
    } else {
      return EventResult.UNHANDLED;
    }
    return EventResult.HANDLED;
  }

  private static void handleConfirmation(KeyEvent event, Shell shell) {
    boolean dangerous = shell.confirmation().dangerous();
    boolean yes = event.isTyping() && (event.codePoint() == 'y' || event.codePoint() == 'Y');
    boolean no = event.isTyping() && (event.codePoint() == 'n' || event.codePoint() == 'N');
    boolean enter = event.isKey(KeyCode.ENTER);
    if (yes || (enter && !dangerous)) {
      shell.acceptConfirmation();
    } else if (no || enter || event.isKey(KeyCode.ESCAPE)) {
      shell.cancelConfirmation();
    }
  }

  private static EventResult handleCommandKey(KeyEvent event, Shell shell) {
    TextField input = shell.commandInput();
    if (event.isKey(KeyCode.ESCAPE)) {
      shell.cancelCommand();
    } else if (event.isKey(KeyCode.ENTER)) {
      shell.runCommand();
    } else if (event.isKey(KeyCode.UP)) {
      shell.moveSuggestion(-1);
    } else if (event.isKey(KeyCode.DOWN)) {
      shell.moveSuggestion(1);
    } else if (event.isKey(KeyCode.TAB)) {
      shell.completeCommand();
    } else if (event.isKey(KeyCode.BACKSPACE) && input.isEmpty()) {
      shell.cancelCommand();
    } else if (event.code() == KeyCode.CHAR && event.isTyping() && event.codePoint() == '/'
        && input.isEmpty()) {
      // "//" escapes command mode and types a literal leading slash.
      shell.cancelCommand();
      if (shell.activePage().input() != null) {
        shell.activePage().handlePaste("/");
      }
    } else if (input.handleKey(event)) {
      shell.commandEdited();
    } else {
      return EventResult.UNHANDLED;
    }
    return EventResult.HANDLED;
  }

  /** Pasted text is literal: it goes to the command line or the page, never starts a command. */
  public static EventResult handlePaste(PasteEvent event, Shell shell) {
    if (shell.quitRequested() || shell.confirmation() != null) {
      return EventResult.HANDLED;
    }
    if (shell.commandMode()) {
      shell.commandInput().insert(event.text());
      shell.commandEdited();
      return EventResult.HANDLED;
    }
    return shell.activePage().handlePaste(event.text()) ? EventResult.HANDLED
        : EventResult.UNHANDLED;
  }

  private static final class ShellLayout extends StyledElement<ShellLayout> {
    private final Shell shell;

    private ShellLayout(Shell shell) {
      this.shell = shell;
    }

    @Override
    public Size preferredSize(int width, int height, RenderContext context) {
      return Size.UNKNOWN;
    }

    @Override
    protected void renderContent(Frame frame, Rect area, RenderContext context) {
      context.renderChild(layout(shell, area.width(), area.height()), frame, area);
    }

    @Override
    public EventResult handlePasteEvent(PasteEvent event) {
      return handlePaste(event, shell);
    }
  }
}
