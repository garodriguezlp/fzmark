package fzmark.adapter.tui.shell;

import dev.tamboui.toolkit.element.StyledElement;
import dev.tamboui.tui.event.KeyEvent;
import fzmark.domain.bookmark.Bookmark;
import java.util.Optional;

/**
 * One screen of the shell. Pages own their state and rendering; the shell owns navigation,
 * commands, confirmations and status. Every method runs on the render thread.
 */
public interface Page {
  /** Renders the page body into a {@code width x height} area. */
  StyledElement<?> render(int width, int height);

  /** Short label shown in the header. */
  String title();

  /** Right-aligned header details, such as counts. */
  default String headerDetail() {
    return "";
  }

  /** Contextual shortcut hints for the footer. */
  String hints();

  /** Handles a key the shell did not claim; returns whether it was used. */
  default boolean handleKey(KeyEvent event) {
    return false;
  }

  /** Receives bracketed-paste text; pasted text is always literal input. */
  default boolean handlePaste(String text) {
    return false;
  }

  /** The page's top input line (for example the catalog filter), if it has one. */
  default TextField input() {
    return null;
  }

  default String inputLabel() {
    return "Filter";
  }

  /** Whether a typed {@code /} is literal text for this page instead of starting a command. */
  default boolean capturesSlash() {
    return false;
  }

  /** Gives the page a chance to consume Esc (for example to clear its filter). */
  default boolean onEscape() {
    return false;
  }

  /** A prompt to confirm before leaving, when leaving would discard work. */
  default Optional<String> discardPrompt() {
    return Optional.empty();
  }

  /** Whether an operation that may already have committed is pending, so leaving must wait. */
  default boolean busy() {
    return false;
  }

  /** The bookmark commands act on, if any. */
  default Optional<Bookmark> selection() {
    return Optional.empty();
  }
}
