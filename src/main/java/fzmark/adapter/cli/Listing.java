package fzmark.adapter.cli;

import fzmark.application.LoadResult;
import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.search.SearchResult;
import fzmark.domain.search.SortMode;
import java.io.PrintWriter;
import java.util.List;

/** Shared list/search output. */
final class Listing {
  private Listing() {}

  static int print(RootCommand root, String query, SortMode sort, boolean json)
      throws Exception {
    LoadResult loaded = root.environment().bookmarks().load();
    if (loaded instanceof LoadResult.Failed failed) {
      return Messages.error(root, failed.message());
    }
    List<Bookmark> bookmarks = ((LoadResult.Loaded) loaded).catalog().search(query, sort).stream()
        .map(SearchResult::bookmark).toList();
    PrintWriter out = root.commandLine().getOut();
    if (json) {
      out.println(JsonOutput.bookmarks(bookmarks));
    } else {
      out.print(TextOutput.bookmarks(bookmarks));
    }
    out.flush();
    return ExitCodes.OK;
  }
}
