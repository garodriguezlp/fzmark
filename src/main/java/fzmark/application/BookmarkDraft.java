package fzmark.application;

import java.util.List;

/** Raw user input for a bookmark, before validation. Name may be blank; tags may be empty. */
public record BookmarkDraft(String url, String name, List<String> tags) {
  public BookmarkDraft {
    url = url == null ? "" : url;
    name = name == null ? "" : name;
    tags = tags == null ? List.of() : List.copyOf(tags);
  }
}
