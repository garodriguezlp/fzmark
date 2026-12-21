package fzmark.adapter.tui;

import dev.tamboui.toolkit.app.ToolkitApp;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.TuiConfig;
import fzmark.adapter.tui.shell.Shell;
import fzmark.adapter.tui.shell.ShellView;
import fzmark.adapter.update.UpdateChecker;
import fzmark.application.BookmarkService;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Full-screen catalog. Store access runs on one worker so loads and writes are serialized;
 * browser, clipboard and editor launches run on another so a slow launcher never delays a save.
 * Nothing writes to stdout or stderr while the terminal UI is active.
 */
public final class FzmarkTui extends ToolkitApp {
  private final ExecutorService storeWorker = Executors.newSingleThreadExecutor(
      runnable -> thread(runnable, "fzmark-store"));
  private final ExecutorService platformWorker = Executors.newSingleThreadExecutor(
      runnable -> thread(runnable, "fzmark-platform"));
  private final BookmarkController controller;
  private final Shell shell;
  private final UpdateChecker updateChecker;

  public FzmarkTui(BookmarkService service, String initialQuery) {
    this(service, initialQuery, null);
  }

  /** {@code updateChecker} may be null to skip the startup release check. */
  public FzmarkTui(BookmarkService service, String initialQuery, UpdateChecker updateChecker) {
    this.updateChecker = updateChecker;
    this.controller = new BookmarkController(service, initialQuery, storeWorker,
        platformWorker);
    this.shell = new Shell(controller.catalogPage(), storeWorker,
        this::dispatch, this::quit);
    controller.attach(shell);
    shell.register(BookmarkCommands.create(controller, shell));
  }

  public List<String> quitNotices() {
    return shell.quitNotices();
  }

  private void dispatch(Runnable action) {
    var current = runner();
    if (current != null) {
      current.runOnRenderThread(action);
    }
  }

  private static Thread thread(Runnable runnable, String name) {
    // Non-daemon: an in-flight write always finishes before the JVM exits.
    Thread thread = new Thread(runnable, name);
    thread.setDaemon(false);
    return thread;
  }

  @Override
  protected TuiConfig configure() {
    return TuiConfig.builder().bracketedPaste(true).build();
  }

  @Override
  protected void onStart() {
    controller.load(Optional.empty(), false);
    checkForUpdate();
  }

  private void checkForUpdate() {
    if (updateChecker == null) {
      return;
    }
    // Dedicated daemon thread so the lookup never competes with store or platform workers.
    Thread thread = new Thread(() -> {
      try {
        updateChecker.check().ifPresent(release -> dispatch(() -> {
          if (!shell.quitRequested()) {
            shell.showUpdateAvailable("Update available: v" + release.version()
                + " \u2014 download at " + release.url());
          }
        }));
      } catch (Throwable ignored) {
        // Best effort: nothing may reach stderr while the TUI runs.
      }
    }, "fzmark-update-check");
    thread.setDaemon(true);
    thread.start();
  }

  @Override
  protected Element render() {
    return ShellView.render(shell);
  }

  @Override
  protected void onStop() {
    storeWorker.shutdown();
    platformWorker.shutdown();
    boolean interrupted = false;
    // Store writes must reach a known outcome before System.exit can kill their thread, so
    // wait for them (bounded by the store's own lock and I/O limits), even if interrupted.
    while (!storeWorker.isTerminated()) {
      try {
        storeWorker.awaitTermination(1, TimeUnit.MINUTES);
      } catch (InterruptedException ex) {
        interrupted = true;
      }
    }
    try {
      if (!platformWorker.awaitTermination(2, TimeUnit.SECONDS)) {
        platformWorker.shutdownNow();
      }
    } catch (InterruptedException ex) {
      platformWorker.shutdownNow();
      interrupted = true;
    }
    if (interrupted) {
      Thread.currentThread().interrupt();
    }
  }
}
