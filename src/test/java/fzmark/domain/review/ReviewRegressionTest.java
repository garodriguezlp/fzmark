package fzmark.domain.review;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.InvalidBookmarkException;
import fzmark.domain.search.Query;
import org.junit.jupiter.api.Test;

class ReviewRegressionTest {
  @Test
  void rejectsMalformedPorts() {
    assertThrows(InvalidBookmarkException.class, () -> Bookmark.of("https://example.com:abc/p"));
    assertThrows(InvalidBookmarkException.class,
        () -> Bookmark.of("https://example.com:80:90/p"));
    Bookmark.of("https://example.com:8443/p");
    Bookmark.of("https://my_host:8443/p");
  }

  @Test
  void splitsQueryOnUnicodeWhitespace() {
    assertEquals(2, Query.parse("arch\u2003docs").terms().size());
  }
}
