package fzmark.adapter.platform;

import fzmark.application.port.ClipboardSupport;
import fzmark.application.port.PlatformException;
import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Copies exact text to the clipboard. Prefers the platform's clipboard command (pbcopy on macOS;
 * wl-copy, xclip or xsel on Linux/BSD) fed through stdin, and falls back to the AWT clipboard
 * when a display is available (always used on Windows, where it preserves Unicode).
 */
public final class SystemClipboardSupport implements ClipboardSupport {
  private final OperatingSystem os;
  private final ProcessRunner processes;
  private final Function<String, String> environment;
  private final AwtClipboard awt;

  /** The AWT clipboard, separated so tests never touch the real system clipboard. */
  @FunctionalInterface
  public interface AwtClipboard {
    /** Returns false when no AWT clipboard is available. */
    boolean copy(String text);

    static AwtClipboard system() {
      return text -> {
        if (GraphicsEnvironment.isHeadless()) {
          return false;
        }
        try {
          Toolkit.getDefaultToolkit().getSystemClipboard()
              .setContents(new StringSelection(text), null);
          return true;
        } catch (RuntimeException | Error ex) {
          return false;
        }
      };
    }
  }

  public SystemClipboardSupport(OperatingSystem os, ProcessRunner processes,
      Function<String, String> environment, AwtClipboard awt) {
    this.os = Objects.requireNonNull(os);
    this.processes = Objects.requireNonNull(processes);
    this.environment = Objects.requireNonNull(environment);
    this.awt = Objects.requireNonNull(awt);
  }

  public static SystemClipboardSupport system() {
    return new SystemClipboardSupport(OperatingSystem.current(), ProcessRunner.system(),
        System::getenv, AwtClipboard.system());
  }

  List<List<String>> candidates() {
    List<List<String>> commands = new ArrayList<>();
    switch (os) {
      case WINDOWS -> { }
      case MACOS -> commands.add(List.of("pbcopy"));
      case OTHER -> {
        if (present("WAYLAND_DISPLAY")) {
          commands.add(List.of("wl-copy"));
        }
        if (present("DISPLAY")) {
          commands.add(List.of("xclip", "-selection", "clipboard"));
          commands.add(List.of("xsel", "--clipboard", "--input"));
        }
      }
    }
    return commands;
  }

  @Override
  public void copy(String text) throws PlatformException {
    Objects.requireNonNull(text);
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    for (List<String> command : candidates()) {
      try {
        Integer exit = processes.start(command, Map.of(), bytes, 3_000);
        if (exit == null || exit == 0) {
          return;
        }
      } catch (IOException ex) {
        // Not installed; try the next option.
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new PlatformException("Interrupted while copying.", ex);
      }
    }
    if (awt.copy(text)) {
      return;
    }
    throw new PlatformException(switch (os) {
      case WINDOWS -> "The Windows clipboard is not available in this session.";
      case MACOS -> "Could not copy: pbcopy is not available.";
      case OTHER -> "No clipboard available. Install wl-clipboard (Wayland) or xclip/xsel (X11),"
          + " or run fzmark in a desktop session.";
    });
  }

  private boolean present(String variable) {
    String value = environment.apply(variable);
    return value != null && !value.isBlank();
  }
}
