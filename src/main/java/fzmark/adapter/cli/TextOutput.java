package fzmark.adapter.cli;

import fzmark.domain.bookmark.Bookmark;
import fzmark.domain.bookmark.Tags;
import java.util.List;

/** Tab-separated text output: {@code url<TAB>name<TAB>tags}, one bookmark per line. */
final class TextOutput {
  private TextOutput() {}

  static String bookmarks(List<Bookmark> bookmarks) {
    StringBuilder out = new StringBuilder();
    for (Bookmark bookmark : bookmarks) {
      out.append(bookmark.url()).append('\t').append(bookmark.name().orElse("")).append('\t')
          .append(Tags.format(bookmark.tags())).append('\n');
    }
    return out.toString();
  }
}
