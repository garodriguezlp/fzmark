package fzmark.adapter.tui.editor;

import static dev.tamboui.toolkit.Toolkit.richText;

import dev.tamboui.text.Line;
import dev.tamboui.text.Span;
import dev.tamboui.text.Text;
import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.adapter.tui.shell.Page;
import fzmark.adapter.tui.shell.TextField;
import fzmark.adapter.tui.text.DisplayText;
import fzmark.adapter.tui.text.SpanBuilder;
import fzmark.adapter.tui.text.Styles;
import fzmark.application.BookmarkDraft;
import fzmark.application.Catalog;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkField;
import fzmark.domain.bookmark.BookmarkKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Add or edit form. Every typed or pasted character is literal (including {@code /}); F2 saves,
 * Tab/Shift+Tab, Up/Down and Enter move between fields, Ctrl+T completes a known tag.
 */
public final class EditorPage implements Page {
  public enum Mode { ADD, EDIT }

  private static final int LABEL = 9;
  private static final int MAX_URL_PREVIEW = 6;
  private static final BookmarkField[] FIELDS = BookmarkField.values();

  private final Mode mode;
  private final BookmarkKey original;
  private final List<String> knownTags;
  private final Consumer<BookmarkDraft> onSave;
  private final TextField url;
  private final TextField name;
  private final TextField tags;
  private final String initialUrl;
  private final String initialName;
  private final String initialTags;
  private int focus;
  private BookmarkField errorField;
  private String error;
  private boolean saving;
  private Catalog snapshot;

  private EditorPage(Mode mode, Bookmark existing, String initialUrlValue, List<String> knownTags,
      Consumer<BookmarkDraft> onSave) {
    this.mode = mode;
    this.original = existing == null ? null : existing.key();
    this.knownTags = List.copyOf(knownTags);
    this.onSave = Objects.requireNonNull(onSave);
    this.initialUrl = existing == null ? initialUrlValue : existing.url();
    this.initialName = existing == null ? "" : existing.name().orElse("");
    this.initialTags = existing == null ? "" : String.join(", ", existing.tags());
    this.url = new TextField(initialUrl);
    this.name = new TextField(initialName);
    this.tags = new TextField(initialTags);
  }

  public static EditorPage add(List<String> knownTags, Consumer<BookmarkDraft> onSave) {
    return new EditorPage(Mode.ADD, null, "", knownTags, onSave);
  }

  public static EditorPage edit(Bookmark bookmark, List<String> knownTags,
      Consumer<BookmarkDraft> onSave) {
    return new EditorPage(Mode.EDIT, Objects.requireNonNull(bookmark), "", knownTags, onSave);
  }

  public Mode mode() {
    return mode;
  }

  /** The key of the bookmark being edited; empty when adding. */
  public Optional<BookmarkKey> original() {
    return Optional.ofNullable(original);
  }

  public BookmarkField focusedField() {
    return FIELDS[focus];
  }

  public TextField field(BookmarkField field) {
    return switch (field) {
      case URL -> url;
      case NAME -> name;
      case TAGS -> tags;
    };
  }

  /** The raw input: tags split on commas; the service trims, de-duplicates and validates. */
  public BookmarkDraft draft() {
    List<String> parts = new ArrayList<>();
    for (String part : tags.value().split(",", -1)) {
      if (!part.isBlank()) {
        parts.add(part);
      }
    }
    return new BookmarkDraft(url.value(), name.value(), parts);
  }

  public boolean dirty() {
    return !url.value().equals(initialUrl) || !name.value().equals(initialName)
        || !tags.value().equals(initialTags);
  }

  public boolean saving() {
    return saving;
  }

  /** A save in flight may already be committing, so the form cannot be left or discarded. */
  @Override
  public boolean busy() {
    return saving;
  }

  /** The catalog snapshot this form was opened from; saves are checked against its revision. */
  public Optional<Catalog> snapshot() {
    return Optional.ofNullable(snapshot);
  }

  /** Binds the form to the snapshot it was opened from and returns itself. */
  public EditorPage openedFrom(Catalog opened) {
    this.snapshot = Objects.requireNonNull(opened);
    return this;
  }

  /** Called when a save attempt finished without committing. */
  public void saveFailed(BookmarkField field, String message) {
    saving = false;
    error = message;
    errorField = field;
    if (field != null) {
      focus = field.ordinal();
    }
  }

  public Optional<String> error() {
    return Optional.ofNullable(error);
  }

  public void save() {
    if (saving) {
      return;
    }
    saving = true;
    error = null;
    errorField = null;
    onSave.accept(draft());
  }

  // ---- page contract ----

  @Override
  public String title() {
    return mode == Mode.ADD ? "Add bookmark" : "Edit bookmark";
  }

  @Override
  public String headerDetail() {
    return saving ? "saving" : dirty() ? "unsaved changes" : "";
  }

  @Override
  public String hints() {
    return "Tab next  Shift+Tab previous  "
        + (focusedField() == BookmarkField.TAGS ? "Ctrl+T complete tag  " : "")
        + "F2 save  Esc cancel";
  }

  @Override
  public boolean capturesSlash() {
    return true;
  }

  @Override
  public Optional<String> discardPrompt() {
    return dirty() ? Optional.of("Discard unsaved changes?") : Optional.empty();
  }

  @Override
  public boolean handleKey(KeyEvent event) {
    if (saving) {
      return !event.isKey(KeyCode.ESCAPE);
    }
    if (event.isKey(KeyCode.F2)) {
      save();
    } else if (event.isKey(KeyCode.TAB)) {
      moveFocus(event.hasShift() ? -1 : 1);
    } else if (event.isKey(KeyCode.UP)) {
      moveFocus(-1);
    } else if (event.isKey(KeyCode.DOWN) || event.isKey(KeyCode.ENTER)) {
      moveFocus(1);
    } else if (event.hasCtrl() && !event.hasAlt() && event.code() == KeyCode.CHAR
        && event.isCharIgnoreCase('t')) {
      completeTag();
    } else if (!event.hasCtrl() && !event.hasAlt() && field(focusedField()).handleKey(event)) {
      edited();
    } else {
      return false;
    }
    return true;
  }

  @Override
  public boolean handlePaste(String text) {
    if (saving) {
      return true;
    }
    field(focusedField()).insert(singleLine(text));
    edited();
    return true;
  }

  private void edited() {
    if (errorField == focusedField()) {
      error = null;
      errorField = null;
    }
  }

  private void moveFocus(int delta) {
    focus = Math.floorMod(focus + delta, FIELDS.length);
  }

  /** Strips line breaks from pasted text; URLs and names are single-line values. */
  static String singleLine(String text) {
    StringBuilder out = new StringBuilder(text.length());
    text.codePoints().forEach(cp -> {
      if (cp != '\r' && cp != '\n') {
        out.appendCodePoint(cp == '\t' ? ' ' : cp);
      }
    });
    return out.toString();
  }

  // ---- tag completion ----

  private String currentTagPrefix() {
    String value = tags.value();
    int comma = value.lastIndexOf(',');
    return value.substring(comma + 1).strip();
  }

  private List<String> enteredTags() {
    String value = tags.value();
    int comma = value.lastIndexOf(',');
    List<String> entered = new ArrayList<>();
    if (comma >= 0) {
      for (String part : value.substring(0, comma).split(",")) {
        if (!part.isBlank()) {
          entered.add(part.strip().toLowerCase(Locale.ROOT));
        }
      }
    }
    return entered;
  }

  /** Known tags starting with the tag being typed, excluding ones already entered. */
  public List<String> tagSuggestions() {
    String prefix = currentTagPrefix().toLowerCase(Locale.ROOT);
    List<String> entered = enteredTags();
    List<String> matches = new ArrayList<>();
    for (String tag : knownTags) {
      String folded = tag.toLowerCase(Locale.ROOT);
      if (folded.startsWith(prefix) && !entered.contains(folded) && !folded.equals(prefix)) {
        matches.add(tag);
      }
    }
    return matches;
  }

  private void completeTag() {
    if (focusedField() != BookmarkField.TAGS) {
      return;
    }
    List<String> suggestions = tagSuggestions();
    if (suggestions.isEmpty()) {
      return;
    }
    String value = tags.value();
    int comma = value.lastIndexOf(',');
    String head = comma >= 0 ? value.substring(0, comma + 1) + " " : "";
    tags.set(head + suggestions.get(0) + ", ");
    tags.end();
    edited();
  }

  // ---- rendering ----

  @Override
  public StyledElement<?> render(int width, int height) {
    return richText(Text.from(lines(width, height)));
  }

  List<Line> lines(int width, int height) {
    List<Line> lines = new ArrayList<>();
    lines.add(Line.from(""));
    int fieldWidth = Math.max(1, width - LABEL - 1);
    for (BookmarkField field : FIELDS) {
      lines.add(fieldLine(field, fieldWidth));
    }
    String value = url.value();
    if (DisplayText.width(value) > fieldWidth) {
      lines.add(Line.from(""));
      lines.add(new SpanBuilder().raw(" Full URL (" + value.length() + " characters)",
          Styles.DIM).line());
      List<DisplayText.Piece> rows = DisplayText.wrap(value, 0, value.length(), width - 2);
      int shown = Math.min(rows.size(), MAX_URL_PREVIEW);
      for (int i = 0; i < shown; i++) {
        List<DisplayText.Piece> pieces = i == shown - 1 && rows.size() > shown
            ? DisplayText.middle(value, rows.get(i).start(), value.length(), width - 2)
            : List.of(rows.get(i));
        lines.add(new SpanBuilder().raw(" ", Styles.PLAIN)
            .pieces(value, pieces, offset -> false, Styles.PLAIN, Styles.PLAIN).line());
      }
    }
    lines.add(Line.from(""));
    if (focusedField() == BookmarkField.TAGS) {
      List<String> suggestions = tagSuggestions();
      SpanBuilder line = new SpanBuilder().raw(" Suggested tags: ", Styles.DIM);
      if (suggestions.isEmpty()) {
        line.raw(knownTags.isEmpty() ? "none yet" : "no matches", Styles.DIM);
      }
      for (int i = 0; i < suggestions.size(); i++) {
        String tag = suggestions.get(i);
        if (line.width() + DisplayText.width(tag) + 6 > width) {
          line.raw("+" + (suggestions.size() - i), Styles.DIM);
          break;
        }
        line.raw(tag, i == 0 ? Styles.ACCENT : Styles.TAG);
        if (i < suggestions.size() - 1) {
          line.raw(" \u00b7 ", Styles.DIM);
        }
      }
      lines.add(line.line());
    } else {
      lines.add(new SpanBuilder().raw(" Separate tags with commas; spaces inside a tag are kept.",
          Styles.DIM).line());
    }
    if (error != null) {
      String message = " " + error;
      lines.add(new SpanBuilder().pieces(message,
          DisplayText.end(message, 0, message.length(), width), offset -> false, Styles.ERROR,
          Styles.ERROR).line());
    } else if (saving) {
      lines.add(new SpanBuilder().raw(" Saving...", Styles.DIM).line());
    }
    return lines.size() <= height ? lines : new ArrayList<>(lines.subList(0, Math.max(0, height)));
  }

  private Line fieldLine(BookmarkField field, int fieldWidth) {
    boolean focused = focusedField() == field && !saving;
    String label = " " + field.label() + (field == BookmarkField.URL ? " *" : "");
    SpanBuilder spans = new SpanBuilder()
        .raw(label, focused ? Styles.ACCENT : field == errorField ? Styles.ERROR : Styles.DIM)
        .padTo(LABEL, Styles.PLAIN);
    List<Span> all = new ArrayList<>(spans.line().spans());
    all.addAll(field(field).render(fieldWidth, focused, Styles.PLAIN).spans());
    return Line.from(all);
  }
}
