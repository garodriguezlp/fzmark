package fzmark.adapter.tui.shell;

import java.util.Locale;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * A slash command: single lowercase word, optional {@code Ctrl+<letter>} shortcut, and an
 * availability predicate deciding when it is suggested and runnable.
 */
public record ShellCommand(String name, char shortcut, String description,
    BooleanSupplier available, Runnable action) {
  public static final char NO_SHORTCUT = '\0';

  /**
   * Letters terminals or operating systems intercept or alias (copy/paste, select-all, find,
   * undo/suspend, flow control, end of input, delete-word, Tab, Enter and Backspace).
   */
  public static final String RESERVED_SHORTCUTS = "acdfhijmqsvwz";

  public ShellCommand {
    Objects.requireNonNull(name);
    Objects.requireNonNull(description);
    Objects.requireNonNull(available);
    Objects.requireNonNull(action);
    if (!name.matches("[a-z][a-z0-9]*")) {
      throw new IllegalArgumentException("Invalid command name: " + name);
    }
    if (shortcut != NO_SHORTCUT
        && (shortcut < 'a' || shortcut > 'z' || RESERVED_SHORTCUTS.indexOf(shortcut) >= 0)) {
      throw new IllegalArgumentException("Invalid shortcut for /" + name + ": Ctrl+" + shortcut);
    }
  }

  public boolean hasShortcut() {
    return shortcut != NO_SHORTCUT;
  }

  public String shortcutLabel() {
    return hasShortcut() ? "Ctrl+" + String.valueOf(shortcut).toUpperCase(Locale.ROOT) : "";
  }
}
