package fzmark.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fzmark.application.port.PlatformException;
import fzmark.application.port.StoreException;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.BookmarkField;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BookmarkServiceTest {
  private final Fakes.Store store = new Fakes.Store();
  private final Fakes.Platform platform = new Fakes.Platform();
  private final BookmarkService service = new BookmarkService(store, platform, platform,
      platform);

  private Catalog catalog() {
    return ((LoadResult.Loaded) service.load()).catalog();
  }

  private static BookmarkDraft draft(String url, String name, String... tags) {
    return new BookmarkDraft(url, name, List.of(tags));
  }

  @Test
  void addsAValidBookmark() {
    MutationResult result = service.add(catalog(),
        draft("https://portal.example.com/a", " Arch ", "docs", " Docs", "work"));
    MutationResult.Saved saved = assertInstanceOf(MutationResult.Saved.class, result);
    assertEquals(Optional.of("Arch"), saved.bookmark().name());
    assertEquals(List.of("docs", "work"), saved.bookmark().tags());
    assertEquals(1, saved.catalog().size());
    assertEquals(1, store.writes);
  }

  @Test
  void rejectsInvalidInputWithoutWriting() {
    MutationResult.Invalid invalid = assertInstanceOf(MutationResult.Invalid.class,
        service.add(catalog(), draft("not a url", "")));
    assertEquals(BookmarkField.URL, invalid.field());
    assertEquals(0, store.writes);
  }

  @Test
  void rejectsExactDuplicates() {
    store.bookmarks.add(Bookmark.of("https://portal.example.com/a"));
    MutationResult.Duplicate duplicate = assertInstanceOf(MutationResult.Duplicate.class,
        service.add(catalog(), draft("https://portal.example.com/a", "Other")));
    assertEquals("https://portal.example.com/a", duplicate.existing().url());
    assertEquals(0, store.writes);
  }

  @Test
  void urlsDifferingOnlyInCaseOrQueryAreNotDuplicates() {
    store.bookmarks.add(Bookmark.of("https://portal.example.com/a"));
    assertInstanceOf(MutationResult.Saved.class,
        service.add(catalog(), draft("https://portal.example.com/A", "")));
    assertInstanceOf(MutationResult.Saved.class,
        service.add(catalog(), draft("https://portal.example.com/a?x=1", "")));
  }

  @Test
  void updatesKeepingPositionAndRejectsCollisions() {
    store.bookmarks.add(Bookmark.of("https://a.example.com/"));
    store.bookmarks.add(Bookmark.of("https://b.example.com/"));
    Catalog base = catalog();
    MutationResult.Saved saved = assertInstanceOf(MutationResult.Saved.class, service.update(
        base, Bookmark.of("https://a.example.com/").key(),
        draft("https://c.example.com/", "C")));
    assertEquals("https://c.example.com/", saved.catalog().bookmarks().get(0).url());
    assertInstanceOf(MutationResult.Duplicate.class, service.update(saved.catalog(),
        Bookmark.of("https://c.example.com/").key(), draft("https://b.example.com/", "")));
  }

  @Test
  void updateAndDeleteReportMissingBookmarks() {
    Catalog base = catalog();
    assertInstanceOf(MutationResult.NotFound.class, service.update(base,
        Bookmark.of("https://gone.example.com/").key(), draft("https://x.example.com/", "")));
    assertInstanceOf(MutationResult.NotFound.class,
        service.delete(base, Bookmark.of("https://gone.example.com/").key()));
  }

  @Test
  void deletesBookmarks() {
    store.bookmarks.add(Bookmark.of("https://a.example.com/"));
    MutationResult.Saved saved = assertInstanceOf(MutationResult.Saved.class,
        service.delete(catalog(), Bookmark.of("https://a.example.com/").key()));
    assertEquals(0, saved.catalog().size());
  }

  @Test
  void reportsConflictWhenTheFileChangedSinceLoading() {
    Catalog base = catalog();
    store.externalEdit();
    assertInstanceOf(MutationResult.Conflict.class,
        service.add(base, draft("https://a.example.com/", "")));
    assertEquals(0, store.writes);
  }

  @Test
  void refusesToRewriteReadOnlyStores() {
    store.readOnly = Optional.of("unknown fields");
    Catalog base = catalog();
    assertEquals(Optional.of("unknown fields"), base.readOnlyReason());
    assertInstanceOf(MutationResult.Conflict.class,
        service.add(base, draft("https://a.example.com/", "")));
    assertEquals(0, store.writes);
  }

  @Test
  void reportsWriteFailures() {
    store.failWrite = new StoreException(StoreException.Kind.IO, "disk full");
    MutationResult.Failed failed = assertInstanceOf(MutationResult.Failed.class,
        service.add(catalog(), draft("https://a.example.com/", "")));
    assertEquals("disk full", failed.message());
  }

  @Test
  void reportsLoadFailures() {
    store.failLoad = new StoreException(StoreException.Kind.MALFORMED, "bad json");
    LoadResult.Failed failed = assertInstanceOf(LoadResult.Failed.class, service.load());
    assertEquals(StoreException.Kind.MALFORMED, failed.kind());
  }

  @Test
  void opensAndCopiesTheOriginalUrl() {
    Bookmark bookmark = Bookmark.of("https://a.example.com/x?y=1&z=%20");
    assertTrue(service.open(bookmark).succeeded());
    assertTrue(service.copy(bookmark).succeeded());
    assertEquals(List.of(bookmark.url()), platform.opened);
    assertEquals(List.of(bookmark.url()), platform.copied);
  }

  @Test
  void platformFailuresBecomeFailedResults() {
    platform.failure = new PlatformException("No browser found.");
    ActionResult result = service.open(Bookmark.of("https://a.example.com/"));
    assertFalse(result.succeeded());
    assertEquals("No browser found.", result.message());
    assertFalse(service.editStore().succeeded());
  }

  @Test
  void editStoreInitializesAndOpensTheEditor() {
    assertTrue(service.editStore().succeeded());
    assertTrue(store.initialized);
    assertEquals(1, platform.editorOpens);
  }

  @Test
  void catalogKnowsTagsAcrossBookmarks() {
    store.bookmarks.add(Bookmark.fromInput("https://a.example.com/", "", List.of("work",
        "docs")));
    store.bookmarks.add(Bookmark.fromInput("https://b.example.com/", "", List.of("Docs",
        "reference")));
    assertEquals(List.of("docs", "reference", "work"), catalog().knownTags());
  }
}
