package fzmark.adapter.platform;

import fzmark.application.port.BrowserLauncher;
import fzmark.application.port.PlatformException;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Opens URLs with the platform's URL handler, passing the complete URL as one argument. On
 * Windows it uses {@code rundll32 url.dll,FileProtocolHandler} rather than {@code cmd /c start},
 * so {@code &}, {@code %}, {@code ^} and quotes are never interpreted by a shell.
 */
public final class SystemBrowserLauncher implements BrowserLauncher {
  private final OperatingSystem os;
  private final ProcessRunner processes;

  public SystemBrowserLauncher(OperatingSystem os, ProcessRunner processes) {
    this.os = Objects.requireNonNull(os);
    this.processes = Objects.requireNonNull(processes);
  }

  public static SystemBrowserLauncher system() {
    return new SystemBrowserLauncher(OperatingSystem.current(), ProcessRunner.system());
  }

  static List<String> command(OperatingSystem os, String url) {
    return switch (os) {
      case WINDOWS -> List.of("rundll32", "url.dll,FileProtocolHandler", url);
      case MACOS -> List.of("open", url);
      case OTHER -> List.of("xdg-open", url);
    };
  }

  @Override
  public void open(String url) throws PlatformException {
    List<String> command = command(os, Objects.requireNonNull(url));
    Integer exit;
    try {
      exit = processes.start(command, Map.of(), null, 3_000);
    } catch (IOException ex) {
      throw new PlatformException("Could not start " + command.get(0)
          + " to open the browser. Is a desktop browser available?", ex);
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      throw new PlatformException("Interrupted while opening the browser.", ex);
    }
    if (exit != null && exit != 0) {
      throw new PlatformException(command.get(0) + " could not open the URL (exit code "
          + exit + ").");
    }
  }
}
