package fzmark.domain.bookmark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BookmarkTest {
  @ParameterizedTest
  @ValueSource(strings = {
      "https://portal.example.com/a/b?view=summary#top",
      "http://localhost:8080/",
      "http://127.0.0.1/status",
      "http://[::1]:9000/x",
      "https://intranet/wiki",
      "HTTPS://Portal.Example.com/Path"})
  void acceptsAbsoluteWebUrls(String url) {
    WebUrl.validate(url);
    assertEquals(url, Bookmark.of(url).url());
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "", "portal.example.com/a", "ftp://files.example.com/x", "file:///etc/hosts",
      "https://user:secret@portal.example.com/", "https:///no-host",
      "https://portal.example.com/a\nb", "mailto:someone@example.com", " https://x.example.com"})
  void rejectsUnsupportedOrUnsafeUrls(String url) {
    InvalidBookmarkException ex = assertThrows(InvalidBookmarkException.class,
        () -> Bookmark.of(url));
    assertEquals(BookmarkField.URL, ex.field());
    assertFalse(ex.getMessage().contains("secret"), "messages must not echo URLs");
  }

  @Test
  void keepsTheUrlExactlyAsWritten() {
    String url = "https://Portal.Example.com:443/A/../b/?q=%20x&Z=1#Frag";
    Bookmark bookmark = Bookmark.of(url);
    assertEquals(url, bookmark.url());
    assertEquals(url, bookmark.key().url());
    assertEquals("Portal.Example.com", bookmark.host());
    assertEquals("Portal.Example.com:443", WebUrl.authority(url));
  }

  @Test
  void differentUrlsOnTheSameHostAreDifferentBookmarks() {
    Bookmark first = Bookmark.of("https://portal.example.com/x/v1");
    Bookmark second = Bookmark.of("https://portal.example.com/x/v1?view=summary");
    assertFalse(first.key().equals(second.key()));
  }

  @Test
  void afterAuthorityOffsetPointsAtThePath() {
    String url = "https://portal.example.com:8443/a?b#c";
    assertEquals(url.indexOf("/a"), WebUrl.afterAuthorityOffset(url));
    assertEquals("https://x.example.com".length(),
        WebUrl.afterAuthorityOffset("https://x.example.com"));
    String queryOnly = "https://portal.example.com?b=1";
    assertEquals(queryOnly.indexOf('?'), WebUrl.afterAuthorityOffset(queryOnly));
  }

  @Test
  void acceptsVeryLongUrls() {
    String url = "https://files.example.com/" + "a".repeat(2_500) + "?id=" + "9".repeat(500);
    assertEquals(url, Bookmark.of(url).url());
  }

  @Test
  void blankNameBecomesEmptyAndNameIsTrimmed() {
    assertEquals(Optional.empty(),
        Bookmark.fromInput("https://x.example.com/", "   ", List.of()).name());
    assertEquals(Optional.of("Architecture"),
        Bookmark.fromInput("https://x.example.com/", "  Architecture ", List.of()).name());
  }

  @Test
  void rejectsControlCharactersInNames() {
    InvalidBookmarkException ex = assertThrows(InvalidBookmarkException.class,
        () -> Bookmark.fromInput("https://x.example.com/", "a\u0007b", List.of()));
    assertEquals(BookmarkField.NAME, ex.field());
  }

  @Test
  void toStringDoesNotRevealTheUrl() {
    assertFalse(Bookmark.of("https://private.example.com/secret-path").toString()
        .contains("secret-path"));
  }

  @Test
  void tagsAreTrimmedAndDeduplicatedCaseInsensitively() {
    assertEquals(List.of("Docs", "work", "shared reference"),
        Tags.normalize(List.of(" Docs ", "work", "docs", "", "WORK", "shared reference")));
    assertEquals(List.of("docs", "work item"), Tags.parse("docs, work item ,,DOCS"));
    assertEquals("docs, work", Tags.format(List.of("docs", "work")));
  }

  @Test
  void tagsCannotContainCommasOrControlCharacters() {
    assertThrows(InvalidBookmarkException.class, () -> Tags.normalize(List.of("a,b")));
    assertThrows(InvalidBookmarkException.class, () -> Tags.normalize(List.of("a\tb")));
    assertTrue(Tags.parse("").isEmpty());
  }
}
