package fzmark.domain.bookmark;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Tag normalization and parsing rules shared by every interface. */
public final class Tags {
  /** Separator for typed tag lists; JSON stores tags as an array. */
  public static final char SEPARATOR = ',';

  private Tags() {}

  /**
   * Trims each tag, drops empty entries and removes case-insensitive duplicates, keeping the
   * first spelling. Order is otherwise preserved.
   */
  public static List<String> normalize(List<String> tags) {
    Map<String, String> unique = new LinkedHashMap<>();
    for (String tag : Objects.requireNonNull(tags)) {
      String trimmed = Objects.requireNonNull(tag, "tag").strip();
      if (trimmed.isEmpty()) {
        continue;
      }
      if (TextRules.containsControl(trimmed)) {
        throw new InvalidBookmarkException(BookmarkField.TAGS,
            "Tags must not contain control characters or line breaks.");
      }
      if (trimmed.indexOf(SEPARATOR) >= 0) {
        throw new InvalidBookmarkException(BookmarkField.TAGS,
            "Tags must not contain commas; commas separate tags.");
      }
      unique.putIfAbsent(fold(trimmed), trimmed);
    }
    return List.copyOf(unique.values());
  }

  /** Splits comma-separated input; spaces inside a tag are kept. */
  public static List<String> parse(String input) {
    if (input == null || input.isBlank()) {
      return List.of();
    }
    List<String> tags = new ArrayList<>();
    for (String part : input.split(String.valueOf(SEPARATOR), -1)) {
      tags.add(part);
    }
    return normalize(tags);
  }

  public static String format(List<String> tags) {
    return String.join(SEPARATOR + " ", tags);
  }

  static String fold(String tag) {
    return tag.toLowerCase(Locale.ROOT);
  }
}
