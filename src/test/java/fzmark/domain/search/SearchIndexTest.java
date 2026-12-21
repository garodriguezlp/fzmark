package fzmark.domain.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fzmark.domain.bookmark.Bookmark;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SearchIndexTest {
  private static Bookmark bookmark(String url, String name, String... tags) {
    return Bookmark.fromInput(url, name, List.of(tags));
  }

  private static List<String> urls(List<SearchResult> results) {
    return results.stream().map(result -> result.bookmark().url()).toList();
  }

  @Test
  void emptyQueryReturnsEverythingInHostOrder() {
    SearchIndex index = SearchIndex.of(List.of(
        bookmark("https://wiki.example.org/b", ""),
        bookmark("https://api.example.net/a", ""),
        bookmark("https://wiki.example.org/a", "")));
    assertEquals(List.of("https://api.example.net/a", "https://wiki.example.org/a",
        "https://wiki.example.org/b"), urls(index.search("", SortMode.HOST)));
  }

  @Test
  void everyTermMustMatchSomeField() {
    SearchIndex index = SearchIndex.of(List.of(
        bookmark("https://portal.example.com/reference/architecture/v2", "Architecture",
            "docs"),
        bookmark("https://portal.example.com/reference/archive", "Archive", "records")));
    assertEquals(List.of("https://portal.example.com/reference/architecture/v2"),
        urls(index.search("arch docs", SortMode.RELEVANCE)));
    assertTrue(index.search("arch missingterm", SortMode.RELEVANCE).isEmpty());
  }

  @Test
  void matchesContiguousTermsCaseInsensitivelyAndRejectsScatteredCharacters() {
    SearchIndex index = SearchIndex.of(List.of(
        bookmark("https://portal.example.com/resources/teams/engineering", "")));
    assertEquals(1, index.search("ENGINEER", SortMode.HOST).size());
    assertEquals(1, index.search("example.com/res", SortMode.HOST).size());
    assertTrue(index.search("PRTLENG", SortMode.HOST).isEmpty());
    assertTrue(index.search("jen", SortMode.HOST).isEmpty());
  }

  @Test
  void hiddenTagsAndLongUrlTailsAreSearchable() {
    String longUrl = "https://files.example.com/" + "segment/".repeat(300) + "needle-at-end";
    List<String> tags = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      tags.add("tag" + i);
    }
    tags.add("hiddenlast");
    SearchIndex index = SearchIndex.of(List.of(
        Bookmark.fromInput(longUrl, "", tags),
        bookmark("https://other.example.com/", "")));
    List<SearchResult> byUrl = index.search("needle-at-end", SortMode.RELEVANCE);
    assertEquals(List.of(longUrl), urls(byUrl));
    int end = longUrl.length() - 1;
    assertTrue(byUrl.get(0).highlights().isMatched(FieldRef.URL, end));
    List<SearchResult> byTag = index.search("hiddenlast", SortMode.RELEVANCE);
    assertEquals(List.of(longUrl), urls(byTag));
    assertTrue(byTag.get(0).highlights().hasMatch(FieldRef.tag(40)));
  }

  @Test
  void hundredsOfUrlsOnOneHostStayDistinctAndOrderedByFullUrl() {
    List<Bookmark> bookmarks = new ArrayList<>();
    for (int i = 149; i >= 0; i--) {
      bookmarks.add(bookmark(String.format("https://portal.example.com/records/%03d", i), ""));
    }
    SearchIndex index = SearchIndex.of(bookmarks);
    List<String> sorted = urls(index.search("", SortMode.HOST));
    assertEquals(150, sorted.size());
    assertEquals("https://portal.example.com/records/000", sorted.get(0));
    assertEquals("https://portal.example.com/records/149", sorted.get(149));
    assertEquals(List.of("https://portal.example.com/records/042"),
        urls(index.search("records/042", SortMode.RELEVANCE)));
  }

  @Test
  void relevancePrefersContiguousAndPrefixMatches() {
    SearchIndex index = SearchIndex.of(List.of(
        bookmark("https://a.example.com/x", "Gradual relocation of pieces"),
        bookmark("https://b.example.com/x", "Grafana")));
    assertEquals("https://b.example.com/x",
        urls(index.search("graf", SortMode.RELEVANCE)).get(0));
  }

  @Test
  void contiguousMatchesAreHighlightedExactly() {
    SearchIndex index = SearchIndex.of(List.of(bookmark("https://x.example.com/", "My Wiki")));
    SearchResult result = index.search("wiki", SortMode.HOST).get(0);
    assertTrue(result.highlights().isMatched(FieldRef.NAME, 3));
    assertTrue(result.highlights().isMatched(FieldRef.NAME, 6));
    assertFalse(result.highlights().isMatched(FieldRef.NAME, 0));
  }

  @Test
  void sortModesAreDeterministicWithUnnamedAndUntaggedLast() {
    Bookmark named = bookmark("https://z.example.com/", "Alpha", "beta");
    Bookmark unnamed = bookmark("https://a.example.com/", "", "alpha");
    Bookmark untagged = bookmark("https://m.example.com/", "Beta");
    SearchIndex index = SearchIndex.of(List.of(untagged, unnamed, named));
    assertEquals(List.of(named.url(), untagged.url(), unnamed.url()),
        urls(index.search("", SortMode.NAME)));
    assertEquals(List.of(unnamed.url(), named.url(), untagged.url()),
        urls(index.search("", SortMode.TAGS)));
    assertEquals(List.of(unnamed.url(), untagged.url(), named.url()),
        urls(index.search("", SortMode.URL)));
  }

  @Test
  void equalScoresFallBackToStableBookmarkOrder() {
    SearchIndex index = SearchIndex.of(List.of(
        bookmark("https://b.example.com/doc", ""),
        bookmark("https://a.example.com/doc", "")));
    assertEquals(List.of("https://a.example.com/doc", "https://b.example.com/doc"),
        urls(index.search("doc", SortMode.RELEVANCE)));
  }

  @Test
  void sortKeysParse() {
    assertEquals(SortMode.RELEVANCE, SortMode.fromKey(" Relevance ").orElseThrow());
    assertTrue(SortMode.fromKey("size").isEmpty());
  }

  @Test
  void queryIgnoresExtraWhitespace() {
    assertTrue(Query.parse("   ").isEmpty());
    assertEquals(2, Query.parse("  a   b ").terms().size());
  }
}
