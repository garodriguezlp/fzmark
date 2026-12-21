package fzmark.domain.bookmark;

/** Small character rules shared by bookmark fields. */
final class TextRules {
  private TextRules() {}

  static boolean containsControl(String value) {
    return value.codePoints().anyMatch(TextRules::isControl);
  }

  static boolean isControl(int codePoint) {
    int type = Character.getType(codePoint);
    return Character.isISOControl(codePoint) || type == Character.LINE_SEPARATOR
        || type == Character.PARAGRAPH_SEPARATOR;
  }
}
