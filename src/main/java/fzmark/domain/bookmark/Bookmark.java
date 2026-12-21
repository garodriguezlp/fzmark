package fzmark.domain.bookmark;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One saved destination: a complete web URL (the identity), an optional name and any number of
 * tags. Instances are always valid and immutable.
 */
public record Bookmark(String url, Optional<String> name, List<String> tags) {
  public Bookmark {
    WebUrl.validate(url);
    name = Objects.requireNonNull(name).map(String::strip).filter(value -> !value.isEmpty());
    name.ifPresent(Bookmark::validateName);
    tags = Tags.normalize(tags);
  }

  /** Builds a bookmark from raw user input, trimming accidental outer whitespace on the URL. */
  public static Bookmark fromInput(String url, String name, List<String> tags) {
    return new Bookmark(url == null ? "" : url.strip(), Optional.ofNullable(name),
        tags == null ? List.of() : tags);
  }

  public static Bookmark of(String url) {
    return new Bookmark(url, Optional.empty(), List.of());
  }

  public BookmarkKey key() {
    return new BookmarkKey(url);
  }

  /** Host as written in the URL, without port. Display and sorting only. */
  public String host() {
    return WebUrl.host(url);
  }

  private static void validateName(String name) {
    if (TextRules.containsControl(name)) {
      throw new InvalidBookmarkException(BookmarkField.NAME,
          "Name must not contain control characters or line breaks.");
    }
  }

  @Override
  public String toString() {
    // Bookmark data is private; never leak it through accidental logging.
    return "Bookmark[redacted]";
  }
}
