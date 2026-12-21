package fzmark.adapter.cli;

import fzmark.domain.bookmark.Bookmark;
import java.util.List;

/** Minimal, dependency-free JSON rendering for machine-readable CLI output. */
final class JsonOutput {
  private JsonOutput() {}

  static String bookmarks(List<Bookmark> bookmarks) {
    StringBuilder json = new StringBuilder("[");
    for (int i = 0; i < bookmarks.size(); i++) {
      Bookmark bookmark = bookmarks.get(i);
      json.append(i == 0 ? "\n  {" : ",\n  {");
      json.append("\"url\": ").append(string(bookmark.url()));
      json.append(", \"host\": ").append(string(bookmark.host()));
      json.append(", \"name\": ").append(bookmark.name().map(JsonOutput::string).orElse("null"));
      json.append(", \"tags\": [");
      for (int t = 0; t < bookmark.tags().size(); t++) {
        json.append(t == 0 ? "" : ", ").append(string(bookmark.tags().get(t)));
      }
      json.append("]}");
    }
    return json.append(bookmarks.isEmpty() ? "]" : "\n]").toString();
  }

  static String string(String value) {
    StringBuilder out = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20 || c == 0x7f) {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    return out.append('"').toString();
  }
}
