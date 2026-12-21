package fzmark.adapter.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fzmark.application.port.Revision;
import fzmark.application.port.StoreException;
import fzmark.application.port.StoreSnapshot;
import fzmark.domain.bookmark.Bookmark;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonBookmarkStoreTest {
  @TempDir Path dir;

  private Path file() {
    return dir.resolve("nested").resolve("bookmarks.json");
  }

  private JsonBookmarkStore store() {
    return new JsonBookmarkStore(file());
  }

  private void write(String json) throws Exception {
    Files.createDirectories(file().getParent());
    Files.writeString(file(), json, StandardCharsets.UTF_8);
  }

  private StoreException.Kind failureKind(String json) throws Exception {
    write(json);
    return assertThrows(StoreException.class, () -> store().load()).kind();
  }

  @Test
  void missingFileIsAnEmptyWritableCatalogAndIsNotCreatedByReading() throws Exception {
    StoreSnapshot snapshot = store().load();
    assertTrue(snapshot.bookmarks().isEmpty());
    assertEquals(Revision.ABSENT, snapshot.revision());
    assertFalse(Files.exists(file()));
  }

  @Test
  void firstSaveCreatesTheFile() throws Exception {
    JsonBookmarkStore store = store();
    StoreSnapshot saved = store.replace(List.of(Bookmark.of("https://a.example.com/")),
        Revision.ABSENT);
    assertEquals(1, saved.bookmarks().size());
    assertEquals(saved, store.load());
    assertFalse(Files.exists(store.backupFile()));
  }

  @Test
  void roundTripsUnicodeLongUrlsAndManyTags() throws Exception {
    String url = "https://docs.example.com/\u00e9t\u00e9/" + "x".repeat(3_000)
        + "?q=%E2%9C%93&n=\u65e5\u672c";
    List<String> tags = new java.util.ArrayList<>();
    for (int i = 0; i < 60; i++) {
      tags.add("t\u00e4g " + i);
    }
    Bookmark bookmark = new Bookmark(url, Optional.of("Caf\u00e9 \u2615 \u6587\u66f8"), tags);
    JsonBookmarkStore store = store();
    store.replace(List.of(bookmark), Revision.ABSENT);
    assertEquals(List.of(bookmark), new JsonBookmarkStore(file()).load().bookmarks());
    assertTrue(Files.readString(file()).contains("\"version\" : 1"));
  }

  @Test
  void reportsMalformedJsonWithLocationButNoContent() throws Exception {
    write("{\n  \"version\": 1,\n  \"bookmarks\": [ {\"url\": \"https://secret.example.com/\" ");
    StoreException ex = assertThrows(StoreException.class, () -> store().load());
    assertEquals(StoreException.Kind.MALFORMED, ex.kind());
    assertFalse(ex.getMessage().contains("secret"));
  }

  @Test
  void reportsUnsupportedVersions() throws Exception {
    assertEquals(StoreException.Kind.UNSUPPORTED_VERSION,
        failureKind("{\"version\": 2, \"bookmarks\": []}"));
  }

  @Test
  void reportsInvalidDataAndDuplicates() throws Exception {
    assertEquals(StoreException.Kind.INVALID_DATA, failureKind("[]"));
    assertEquals(StoreException.Kind.INVALID_DATA, failureKind("{\"bookmarks\": []}"));
    assertEquals(StoreException.Kind.INVALID_DATA,
        failureKind("{\"version\": 1, \"bookmarks\": [{\"url\": \"ftp://x.example.com/\"}]}"));
    assertEquals(StoreException.Kind.INVALID_DATA,
        failureKind("{\"version\": 1, \"bookmarks\": [{\"url\": \"https://a.example.com/\"},"
            + " {\"url\": \"https://a.example.com/\"}]}"));
    write("{\"version\": 1, \"bookmarks\": [{\"url\": \"https://a.example.com/\"},"
        + " {\"url\": \"https://a.example.com/\"}]}");
    StoreException ex = assertThrows(StoreException.class, () -> store().load());
    assertTrue(ex.getMessage().contains("bookmarks[1]"), ex.getMessage());
  }

  @Test
  void unknownFieldsMakeTheCatalogReadOnly() throws Exception {
    String json = "{\"version\": 1, \"owner\": \"x\", \"bookmarks\": [{\"url\":"
        + " \"https://a.example.com/\", \"icon\": \"y\"}]}";
    write(json);
    JsonBookmarkStore store = store();
    StoreSnapshot snapshot = store.load();
    assertTrue(snapshot.readOnlyReason().isPresent());
    assertTrue(snapshot.readOnlyReason().get().contains("bookmarks[].icon"));
    StoreException ex = assertThrows(StoreException.class,
        () -> store.replace(List.of(), snapshot.revision()));
    assertEquals(StoreException.Kind.READ_ONLY, ex.kind());
    assertEquals(json, Files.readString(file()));
  }

  @Test
  void detectsConcurrentEditsAndKeepsTheirContent() throws Exception {
    JsonBookmarkStore store = store();
    StoreSnapshot first = store.replace(List.of(Bookmark.of("https://a.example.com/")),
        Revision.ABSENT);
    String external = "{\"version\": 1, \"bookmarks\": [{\"url\": \"https://b.example.com/\"}]}";
    Files.writeString(file(), external);
    StoreException ex = assertThrows(StoreException.class,
        () -> store.replace(List.of(), first.revision()));
    assertEquals(StoreException.Kind.CONFLICT, ex.kind());
    assertEquals(external, Files.readString(file()));
  }

  @Test
  void keepsABackupOfThePreviousVersion() throws Exception {
    JsonBookmarkStore store = store();
    StoreSnapshot first = store.replace(List.of(Bookmark.of("https://a.example.com/")),
        Revision.ABSENT);
    byte[] before = Files.readAllBytes(file());
    store.replace(List.of(), first.revision());
    assertArrayEquals(before, Files.readAllBytes(store.backupFile()));
    assertTrue(store.load().bookmarks().isEmpty());
  }

  @Test
  void initializeIfMissingNeverOverwrites() throws Exception {
    JsonBookmarkStore store = store();
    store.initializeIfMissing();
    assertTrue(store.load().bookmarks().isEmpty());
    write("not json");
    store.initializeIfMissing();
    assertEquals("not json", Files.readString(file()));
  }

  @Test
  void revisionChangesWithContent() {
    assertFalse(JsonBookmarkStore.revision("a".getBytes())
        .equals(JsonBookmarkStore.revision("b".getBytes())));
  }
}
