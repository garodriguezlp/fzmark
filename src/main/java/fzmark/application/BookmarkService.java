package fzmark.application;

import fzmark.application.port.BookmarkStore;
import fzmark.application.port.BrowserLauncher;
import fzmark.application.port.ClipboardSupport;
import fzmark.application.port.EditorLauncher;
import fzmark.application.port.PlatformException;
import fzmark.application.port.StoreException;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkKey;
import fzmark.domain.bookmark.InvalidBookmarkException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The use cases shared by the TUI and CLI. Every mutation is based on a loaded {@link Catalog}
 * and is committed only if the store has not changed since that catalog was read.
 */
public final class BookmarkService {
  private final BookmarkStore store;
  private final BrowserLauncher browser;
  private final ClipboardSupport clipboard;
  private final EditorLauncher editor;

  public BookmarkService(BookmarkStore store, BrowserLauncher browser,
      ClipboardSupport clipboard, EditorLauncher editor) {
    this.store = Objects.requireNonNull(store);
    this.browser = Objects.requireNonNull(browser);
    this.clipboard = Objects.requireNonNull(clipboard);
    this.editor = Objects.requireNonNull(editor);
  }

  public LoadResult load() {
    try {
      return new LoadResult.Loaded(new Catalog(store.load()));
    } catch (StoreException ex) {
      return new LoadResult.Failed(ex.kind(), ex.getMessage());
    }
  }

  public String storeLocation() {
    return store.location();
  }

  public MutationResult add(Catalog base, BookmarkDraft draft) {
    Bookmark bookmark;
    try {
      bookmark = toBookmark(draft);
    } catch (InvalidBookmarkException ex) {
      return new MutationResult.Invalid(ex.field(), ex.getMessage());
    }
    Optional<Bookmark> existing = base.find(bookmark.key());
    if (existing.isPresent()) {
      return new MutationResult.Duplicate(existing.get());
    }
    List<Bookmark> next = new ArrayList<>(base.bookmarks());
    next.add(bookmark);
    return commit(base, next, bookmark);
  }

  public MutationResult update(Catalog base, BookmarkKey original, BookmarkDraft draft) {
    if (base.find(original).isEmpty()) {
      return new MutationResult.NotFound();
    }
    Bookmark bookmark;
    try {
      bookmark = toBookmark(draft);
    } catch (InvalidBookmarkException ex) {
      return new MutationResult.Invalid(ex.field(), ex.getMessage());
    }
    if (!bookmark.key().equals(original)) {
      Optional<Bookmark> collision = base.find(bookmark.key());
      if (collision.isPresent()) {
        return new MutationResult.Duplicate(collision.get());
      }
    }
    List<Bookmark> next = new ArrayList<>(base.size());
    for (Bookmark current : base.bookmarks()) {
      next.add(current.key().equals(original) ? bookmark : current);
    }
    return commit(base, next, bookmark);
  }

  public MutationResult delete(Catalog base, BookmarkKey key) {
    Optional<Bookmark> removed = base.find(key);
    if (removed.isEmpty()) {
      return new MutationResult.NotFound();
    }
    List<Bookmark> next = base.bookmarks().stream()
        .filter(bookmark -> !bookmark.key().equals(key)).toList();
    return commit(base, next, removed.get());
  }

  public ActionResult open(Bookmark bookmark) {
    try {
      browser.open(bookmark.url());
      return ActionResult.done("Opened in browser.");
    } catch (PlatformException ex) {
      return ActionResult.failed(ex.getMessage());
    }
  }

  /** Opens every bookmark in order, continuing past failures, and reports the totals. */
  public ActionResult openAll(List<Bookmark> bookmarks) {
    int opened = 0;
    String firstFailure = null;
    for (Bookmark bookmark : bookmarks) {
      ActionResult result = open(bookmark);
      if (result.succeeded()) {
        opened++;
      } else if (firstFailure == null) {
        firstFailure = result.message();
      }
    }
    String summary = "Opened " + opened + " of " + bookmarks.size() + " bookmarks.";
    return firstFailure == null ? ActionResult.done(summary)
        : ActionResult.failed(summary + " " + firstFailure);
  }

  public ActionResult copy(Bookmark bookmark) {
    try {
      clipboard.copy(bookmark.url());
      return ActionResult.done("Copied URL to clipboard.");
    } catch (PlatformException ex) {
      return ActionResult.failed(ex.getMessage());
    }
  }

  /** Initializes a missing store (never rewrites an existing one) and opens it in the editor. */
  public ActionResult editStore() {
    try {
      store.initializeIfMissing();
      editor.open();
      return ActionResult.done("Opened " + store.location() + " in the editor.");
    } catch (StoreException ex) {
      return ActionResult.failed(ex.getMessage());
    } catch (PlatformException ex) {
      return ActionResult.failed(ex.getMessage());
    }
  }

  public boolean editorUsesTerminal() {
    return editor.usesTerminal();
  }

  private MutationResult commit(Catalog base, List<Bookmark> next, Bookmark subject) {
    if (base.readOnlyReason().isPresent()) {
      return new MutationResult.Conflict(base.readOnlyReason().get());
    }
    try {
      return new MutationResult.Saved(new Catalog(store.replace(next, base.revision())), subject);
    } catch (StoreException ex) {
      return switch (ex.kind()) {
        case CONFLICT, READ_ONLY -> new MutationResult.Conflict(ex.getMessage());
        default -> new MutationResult.Failed(ex.getMessage());
      };
    }
  }

  private static Bookmark toBookmark(BookmarkDraft draft) {
    return Bookmark.fromInput(draft.url(), draft.name(), draft.tags());
  }
}
