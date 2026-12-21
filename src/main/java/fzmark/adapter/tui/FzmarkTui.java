package fzmark.adapter.tui;

import dev.tamboui.toolkit.app.ToolkitApp;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.tui.TuiConfig;
import fzmark.adapter.tui.shell.Shell;
import fzmark.adapter.tui.shell.ShellView;
import fzmark.application.BookmarkService;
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

  public FzmarkTui(BookmarkService service, String initialQuery, boolean exitOnOpen) {
    this.controller = new BookmarkController(service, initialQuery, exitOnOpen, storeWorker,
        platformWorker);
    this.shell = new Shell(controller.catalogPage(), storeWorker,
        this::dispatch, this::quit);
    controller.attach(shell);
    shell.register(BookmarkCommands.create(controller, shell));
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
