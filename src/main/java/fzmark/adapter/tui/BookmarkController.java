package fzmark.adapter.tui;

import fzmark.adapter.tui.catalog.CatalogPage;
import fzmark.adapter.tui.catalog.SortPage;
import fzmark.adapter.tui.details.DetailsPage;
import fzmark.adapter.tui.editor.EditorPage;
import fzmark.adapter.tui.shell.Page;
import fzmark.adapter.tui.shell.Shell;
import fzmark.adapter.tui.shell.Shell.StatusKind;
import fzmark.application.ActionResult;
import fzmark.application.BookmarkDraft;
import fzmark.application.BookmarkService;
import fzmark.application.Catalog;
import fzmark.application.LoadResult;
import fzmark.application.MutationResult;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkField;
import fzmark.domain.bookmark.BookmarkKey;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * Bookmark actions behind the slash commands. Runs on the render thread; store and platform
 * work goes to dedicated single-thread executors so writes are serialized and the UI never
 * blocks. A load generation counter drops results of loads superseded by a later load or save.
 */
final class BookmarkController {
  private final BookmarkService service;
  private final CatalogPage catalog;
  private final Executor storeWorker;
  private final Executor platformWorker;
  private Shell shell;
  private long loadGeneration;

  BookmarkController(BookmarkService service, String initialQuery,
      Executor storeWorker, Executor platformWorker) {
    this.service = Objects.requireNonNull(service);
    this.storeWorker = Objects.requireNonNull(storeWorker);
    this.platformWorker = Objects.requireNonNull(platformWorker);
    this.catalog = new CatalogPage(initialQuery, this::openAndQuit);
  }

  CatalogPage catalogPage() {
    return catalog;
  }

  void attach(Shell attached) {
    this.shell = Objects.requireNonNull(attached);
  }

  // ---- availability ----

  boolean hasSelection() {
    return !(shell.activePage() instanceof EditorPage) && selection().isPresent();
  }

  boolean canAdd() {
    return !(shell.activePage() instanceof EditorPage) && catalog.writable();
  }

  boolean canEdit() {
    return hasSelection() && catalog.writable();
  }

  boolean canSort() {
    return shell.activePage() == catalog && catalog.catalog().isPresent();
  }

  boolean notEditing() {
    return !(shell.activePage() instanceof EditorPage);
  }

  private Optional<Bookmark> selection() {
    return shell.activePage().selection();
  }

  // ---- loading ----

  void refresh() {
    if (!notEditing()) {
      shell.status(StatusKind.INFO, "Save or cancel the form before refreshing.");
      return;
    }
    load(Optional.empty(), true);
  }

  void load(Optional<BookmarkKey> select, boolean announce) {
    long generation = ++loadGeneration;
    catalog.loading();
    shell.runInBackground(storeWorker, service::load, result -> {
      if (generation != loadGeneration) {
        return;
      }
      if (result instanceof LoadResult.Loaded loaded) {
        catalog.loaded(loaded.catalog(), select);
        refreshDetails(loaded.catalog());
        if (loaded.catalog().readOnlyReason().isPresent()) {
          shell.status(StatusKind.INFO, "Read-only: " + loaded.catalog().readOnlyReason().get());
        } else if (announce) {
          shell.status(StatusKind.SUCCESS, "Reloaded " + loaded.catalog().size()
              + (loaded.catalog().size() == 1 ? " bookmark." : " bookmarks."));
        }
      } else if (result instanceof LoadResult.Failed failed) {
        catalog.failed(failed.message());
        shell.status(StatusKind.ERROR, catalog.catalog().isPresent()
            ? "Reload failed; showing the last good catalog (read-only). " + failed.message()
            : failed.message());
      }
    });
  }

  /** Points an open details page at the reloaded value, or closes it if the bookmark is gone. */
  private void refreshDetails(Catalog loaded) {
    for (Page page : shell.openPages()) {
      if (page instanceof DetailsPage details) {
        Optional<Bookmark> current = loaded.find(details.bookmark().key());
        if (current.isPresent()) {
          details.bookmark(current.get());
        } else {
          shell.closePage(details);
        }
      }
    }
  }

  // ---- actions ----

  void open() {
    selection().ifPresentOrElse(this::open,
        () -> shell.status(StatusKind.INFO, "No bookmark selected."));
  }

  /** Enter: opens the bookmark and leaves fzmark once the browser launch succeeded. */
  void openAndQuit(Bookmark bookmark) {
    open(bookmark, true);
  }

  /** {@code /open} and Ctrl+O: opens the bookmark and keeps fzmark running. */
  void open(Bookmark bookmark) {
    open(bookmark, false);
  }

  private void open(Bookmark bookmark, boolean quitAfter) {
    shell.status(StatusKind.INFO, "Opening...");
    shell.runInBackground(platformWorker, () -> service.open(bookmark), result -> {
      report(result);
      if (result.succeeded() && quitAfter) {
        shell.requestQuit();
      }
    });
  }

  boolean canOpenAll() {
    return shell.activePage() == catalog && !catalog.results().isEmpty();
  }

  /** Opens every bookmark matching the current filter, after confirming the count. */
  void openAll() {
    List<Bookmark> matches = catalog.results().stream().map(SearchResult::bookmark).toList();
    if (matches.isEmpty()) {
      shell.status(StatusKind.INFO, "No bookmarks to open.");
      return;
    }
    String noun = matches.size() == 1 ? " bookmark" : " bookmarks";
    shell.confirm("Open " + matches.size() + noun + " in the browser?", matches.size() > 10, () -> {
      shell.status(StatusKind.INFO, "Opening...");
      shell.runInBackground(platformWorker, () -> service.openAll(matches), this::report);
    });
  }

  void copy() {
    selection().ifPresent(bookmark -> shell.runInBackground(
        platformWorker, () -> service.copy(bookmark), this::report));
  }

  void info() {
    selection().ifPresent(bookmark -> {
      if (shell.activePage() instanceof DetailsPage) {
        return;
      }
      shell.open(new DetailsPage(bookmark, this::openAndQuit));
    });
  }

  void add() {
    Optional<Catalog> base = catalog.catalog();
    if (base.isEmpty() || !catalog.writable()) {
      shell.status(StatusKind.ERROR, notWritableMessage());
      return;
    }
    shell.open(EditorPage.add(base.get().knownTags(), this::saveFromEditor)
        .openedFrom(base.get()));
  }

  void edit() {
    Optional<Bookmark> selected = selection();
    Optional<Catalog> base = catalog.catalog();
    if (selected.isEmpty() || base.isEmpty()) {
      return;
    }
    if (!catalog.writable()) {
      shell.status(StatusKind.ERROR, notWritableMessage());
      return;
    }
    shell.open(EditorPage.edit(selected.get(), base.get().knownTags(), this::saveFromEditor)
        .openedFrom(base.get()));
  }

  private void saveFromEditor(BookmarkDraft draft) {
    if (!(shell.activePage() instanceof EditorPage editor)) {
      return;
    }
    Optional<Catalog> base = catalog.catalog();
    if (base.isEmpty() || !catalog.writable()) {
      editor.saveFailed(null, notWritableMessage());
      return;
    }
    // Bind the save to the snapshot the form was opened from, so a reload that finished while
    // the form was open cannot rebase the draft onto newer bytes and overwrite them.
    Catalog snapshot = editor.snapshot().orElse(base.get());
    Optional<BookmarkKey> original = editor.original();
    loadGeneration++;
    shell.runInBackground(storeWorker, () -> original.isPresent()
        ? service.update(snapshot, original.get(), draft) : service.add(snapshot, draft),
        result -> afterSave(editor, result));
  }

  private void afterSave(EditorPage editor, MutationResult result) {
    if (result instanceof MutationResult.Saved saved) {
      shell.closePage(editor);
      catalog.loaded(saved.catalog(), Optional.of(saved.bookmark().key()));
      refreshDetailsAfterEdit(editor, saved);
      shell.status(StatusKind.SUCCESS,
          editor.mode() == EditorPage.Mode.ADD ? "Bookmark saved." : "Changes saved.");
    } else if (result instanceof MutationResult.Invalid invalid) {
      editor.saveFailed(invalid.field(), invalid.field().label() + ": " + invalid.message());
    } else if (result instanceof MutationResult.Duplicate duplicate) {
      editor.saveFailed(BookmarkField.URL, "A bookmark with this exact URL already exists.");
      shell.confirm("This URL is already saved. Edit the existing bookmark instead?", false,
          () -> {
            shell.closePage(editor);
            catalog.catalog().ifPresent(current -> shell.open(EditorPage.edit(
                duplicate.existing(), current.knownTags(), this::saveFromEditor)
                .openedFrom(current)));
          });
    } else if (result instanceof MutationResult.NotFound) {
      editor.saveFailed(null,
          "This bookmark no longer exists. Press Esc, then Ctrl+R to reload.");
    } else if (result instanceof MutationResult.Conflict conflict) {
      editor.saveFailed(null, conflict.message() + " Your draft is kept, but it cannot be saved "
          + "over the newer file: copy what you need, press Esc and confirm to discard the form, "
          + "reload with Ctrl+R, then reopen it.");
    } else if (result instanceof MutationResult.Failed failed) {
      editor.saveFailed(null, "Not saved: " + failed.message());
    }
  }

  private void refreshDetailsAfterEdit(EditorPage editor, MutationResult.Saved saved) {
    if (editor.original().isEmpty()) {
      return;
    }
    for (Page page : shell.openPages()) {
      if (page instanceof DetailsPage details
          && details.bookmark().key().equals(editor.original().get())) {
        details.bookmark(saved.bookmark());
      }
    }
  }

  void delete() {
    Optional<Bookmark> selected = selection();
    Optional<Catalog> base = catalog.catalog();
    if (selected.isEmpty() || base.isEmpty()) {
      return;
    }
    if (!catalog.writable()) {
      shell.status(StatusKind.ERROR, notWritableMessage());
      return;
    }
    Bookmark bookmark = selected.get();
    String label = bookmark.name().orElse(bookmark.host());
    shell.confirm("Delete bookmark \"" + label + "\"? This cannot be undone.", true, () -> {
      Catalog snapshot = catalog.catalog().orElse(base.get());
      loadGeneration++;
      shell.runInBackground(storeWorker, () -> service.delete(snapshot, bookmark.key()),
          result -> afterDelete(bookmark, result));
    });
  }

  private void afterDelete(Bookmark bookmark, MutationResult result) {
    if (result instanceof MutationResult.Saved saved) {
      for (Page page : shell.openPages()) {
        if (page instanceof DetailsPage details && details.bookmark().key()
            .equals(bookmark.key())) {
          shell.closePage(details);
        }
      }
      catalog.loaded(saved.catalog(), Optional.empty());
      shell.status(StatusKind.SUCCESS, "Bookmark deleted.");
    } else if (result instanceof MutationResult.NotFound) {
      shell.status(StatusKind.ERROR, "That bookmark no longer exists; press Ctrl+R to reload.");
    } else if (result instanceof MutationResult.Conflict conflict) {
      shell.status(StatusKind.ERROR, conflict.message() + " Press Ctrl+R to reload.");
    } else if (result instanceof MutationResult.Failed failed) {
      shell.status(StatusKind.ERROR, "Not deleted: " + failed.message());
    }
  }

  void json() {
    if (service.editorUsesTerminal()) {
      shell.status(StatusKind.INFO,
          "The configured editor runs in this terminal; quit and run: fzmark edit-file");
      return;
    }
    shell.runInBackground(platformWorker, service::editStore, result -> {
      report(result);
      if (result.succeeded()) {
        shell.status(StatusKind.SUCCESS, "Opened the bookmark file in your editor. Press Ctrl+R "
            + "after saving it.");
      }
    });
  }

  void sort() {
    shell.open(new SortPage(catalog.sort(), mode -> {
      shell.closeActivePage();
      applySort(mode);
    }));
  }

  void applySort(SortMode mode) {
    catalog.sort(mode);
    shell.status(StatusKind.INFO, "Sorted by " + mode.key() + ".");
  }

  private String notWritableMessage() {
    if (catalog.catalog().isEmpty()) {
      return "The bookmark file could not be read; fix it with /json, then press Ctrl+R.";
    }
    if (catalog.loadError().isPresent()) {
      return "The last reload failed; press Ctrl+R before making changes.";
    }
    return "Read-only: " + catalog.catalog().get().readOnlyReason().orElse("");
  }

  private void report(ActionResult result) {
    shell.status(result.succeeded() ? StatusKind.SUCCESS : StatusKind.ERROR, result.message());
  }

  List<Page> pagesForTest() {
    return shell.openPages();
  }
}
