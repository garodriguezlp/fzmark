package fzmark.adapter.tui.shell;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Render-thread-confined shell state: page navigation, command entry, confirmation, status and
 * quit. Blocking work runs on an executor and its result is applied through {@code dispatch}.
 */
public final class Shell {
  public enum StatusKind { INFO, SUCCESS, ERROR }

  public record Status(StatusKind kind, String message) {}

  public record Confirmation(String prompt, boolean dangerous, Runnable onAccept) {}

  private final Page root;
  private final Deque<Page> pages = new ArrayDeque<>();
  private final List<ShellCommand> commands = new ArrayList<>();
  private final Executor worker;
  private final Consumer<Runnable> dispatch;
  private final Runnable quitAction;
  private TextField command;
  private int suggestionIndex;
  private Confirmation confirmation;
  private Status status;
  private String updateNotice;
  private final List<String> quitNotices = new ArrayList<>();
  private boolean quitRequested;

  public Shell(Page root, Executor worker, Consumer<Runnable> dispatch, Runnable quitAction) {
    this.root = Objects.requireNonNull(root);
    this.worker = Objects.requireNonNull(worker);
    this.dispatch = Objects.requireNonNull(dispatch);
    this.quitAction = Objects.requireNonNull(quitAction);
  }

  public void register(List<ShellCommand> registered) {
    for (ShellCommand candidate : registered) {
      for (ShellCommand existing : commands) {
        if (existing.name().equals(candidate.name())) {
          throw new IllegalArgumentException("Duplicate command /" + candidate.name());
        }
        if (candidate.hasShortcut() && existing.shortcut() == candidate.shortcut()) {
          throw new IllegalArgumentException("Duplicate shortcut " + candidate.shortcutLabel());
        }
      }
      commands.add(candidate);
    }
  }

  public List<ShellCommand> commands() {
    return List.copyOf(commands);
  }

  // ---- navigation ----

  public Page activePage() {
    return pages.isEmpty() ? root : pages.peek();
  }

  public Page root() {
    return root;
  }

  public boolean hasOpenPages() {
    return !pages.isEmpty();
  }

  public void open(Page page) {
    pages.push(Objects.requireNonNull(page));
  }

  /** Replaces the active page (or opens it on the root). */
  public void replace(Page page) {
    if (!pages.isEmpty()) {
      pages.pop();
    }
    pages.push(Objects.requireNonNull(page));
  }

  /** The page directly below the active one, if any. */
  public Optional<Page> previousPage() {
    if (pages.isEmpty()) {
      return Optional.empty();
    }
    List<Page> stack = new ArrayList<>(pages);
    return Optional.of(stack.size() > 1 ? stack.get(1) : root);
  }

  public List<Page> openPages() {
    return List.copyOf(pages);
  }

  /** Leaves the active page, asking first when that would discard work. */
  public void back() {
    if (pages.isEmpty()) {
      return;
    }
    if (pages.peek().busy()) {
      status(StatusKind.INFO, "Wait for the pending save to finish before leaving.");
      return;
    }
    Optional<String> prompt = pages.peek().discardPrompt();
    if (prompt.isPresent()) {
      confirm(prompt.get(), false, this::closeActivePage);
    } else {
      closeActivePage();
    }
  }

  /** Leaves the active page without asking (used after a successful save). */
  public void closeActivePage() {
    if (!pages.isEmpty()) {
      pages.pop();
    }
  }

  public void closePage(Page page) {
    pages.remove(page);
  }

  // ---- commands ----

  public boolean commandMode() {
    return command != null;
  }

  public TextField commandInput() {
    return command;
  }

  public void startCommand() {
    command = new TextField();
    suggestionIndex = 0;
  }

  public void cancelCommand() {
    command = null;
  }

  public int suggestionIndex() {
    return suggestionIndex;
  }

  public void moveSuggestion(int delta) {
    int size = suggestions().size();
    if (size > 0) {
      suggestionIndex = Math.floorMod(suggestionIndex + delta, size);
    }
  }

  public void commandEdited() {
    suggestionIndex = 0;
  }

  /** Available commands whose name starts with the typed text, exact match first. */
  public List<ShellCommand> suggestions() {
    String typed = command == null ? "" : command.value().strip();
    List<ShellCommand> matches = new ArrayList<>();
    for (ShellCommand candidate : commands) {
      if (candidate.name().startsWith(typed) && candidate.available().getAsBoolean()) {
        if (candidate.name().equals(typed)) {
          matches.add(0, candidate);
        } else {
          matches.add(candidate);
        }
      }
    }
    return matches;
  }

  public void completeCommand() {
    List<ShellCommand> suggestions = suggestions();
    if (!suggestions.isEmpty()) {
      command.set(suggestions.get(Math.min(suggestionIndex, suggestions.size() - 1)).name());
    }
  }

  /** Runs the highlighted suggestion (an exact name always wins). */
  public void runCommand() {
    List<ShellCommand> suggestions = suggestions();
    String typed = command == null ? "" : command.value().strip();
    command = null;
    if (suggestions.isEmpty()) {
      status(StatusKind.ERROR, typed.isEmpty() ? "No commands available here."
          : "Unknown or unavailable command: /" + typed);
      return;
    }
    ShellCommand chosen = suggestions.get(0).name().equals(typed) ? suggestions.get(0)
        : suggestions.get(Math.min(suggestionIndex, suggestions.size() - 1));
    chosen.action().run();
  }

  /** Runs the available command bound to {@code Ctrl+letter}; returns whether one ran. */
  public boolean runShortcut(char letter) {
    for (ShellCommand candidate : commands) {
      if (candidate.shortcut() == letter) {
        if (!candidate.available().getAsBoolean()) {
          return false;
        }
        command = null;
        candidate.action().run();
        return true;
      }
    }
    return false;
  }

  public List<ShellCommand> shortcutCommands() {
    return commands.stream().filter(ShellCommand::hasShortcut).toList();
  }

  // ---- confirmation and status ----

  public void confirm(String prompt, boolean dangerous, Runnable onAccept) {
    confirmation = new Confirmation(prompt, dangerous, onAccept);
  }

  public Confirmation confirmation() {
    return confirmation;
  }

  public void acceptConfirmation() {
    Confirmation accepted = confirmation;
    confirmation = null;
    if (accepted != null) {
      accepted.onAccept().run();
    }
  }

  public void cancelConfirmation() {
    confirmation = null;
  }

  public void status(StatusKind kind, String message) {
    status = new Status(kind, message);
  }

  public Status status() {
    return status;
  }

  public void clearStatus() {
    status = null;
  }

  /** Shows a persistent header notice and repeats it after the UI closes. */
  public void showUpdateAvailable(String message) {
    updateNotice = Objects.requireNonNull(message);
    quitNotices.add(message);
  }

  public String updateNotice() {
    return updateNotice;
  }

  public List<String> quitNotices() {
    return List.copyOf(quitNotices);
  }

  // ---- quit and background work ----

  /** Quits, asking first if an open page holds unsaved work. */
  public void requestQuit() {
    for (Page page : pages) {
      if (page.busy()) {
        status(StatusKind.INFO, "Wait for the pending save to finish before quitting.");
        return;
      }
    }
    for (Page page : pages) {
      if (page.discardPrompt().isPresent()) {
        confirm("Discard unsaved changes and quit?", false, this::quit);
        return;
      }
    }
    quit();
  }

  public void quit() {
    quitRequested = true;
    quitAction.run();
  }

  public boolean quitRequested() {
    return quitRequested;
  }

  /**
   * Runs {@code work} off the render thread and applies {@code onResult} on it, unless the user
   * has quit by then. Unexpected failures become an error status rather than a crash.
   */
  public <T> void runInBackground(Supplier<T> work, Consumer<T> onResult) {
    runInBackground(worker, work, onResult);
  }

  /** As {@link #runInBackground(Supplier, Consumer)} on a specific executor. */
  public <T> void runInBackground(Executor executor, Supplier<T> work, Consumer<T> onResult) {
    try {
      executor.execute(() -> {
        T result;
        try {
          result = work.get();
        } catch (RuntimeException ex) {
          dispatch.accept(() -> status(StatusKind.ERROR,
              "Unexpected error (" + ex.getClass().getSimpleName() + ")."));
          return;
        }
        dispatch.accept(() -> {
          if (!quitRequested) {
            onResult.accept(result);
          }
        });
      });
    } catch (RejectedExecutionException ex) {
      status(StatusKind.ERROR, "fzmark is shutting down.");
    }
  }
}
