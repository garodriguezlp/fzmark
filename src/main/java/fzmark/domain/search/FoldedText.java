package fzmark.domain.search;

/**
 * Case-folded code points of a field with the original UTF-16 offset of each code point, so
 * match positions always refer to the untouched original string.
 */
final class FoldedText {
  private final int[] codePoints;
  private final int[] offsets;

  private FoldedText(int[] codePoints, int[] offsets) {
    this.codePoints = codePoints;
    this.offsets = offsets;
  }

  static FoldedText of(String text) {
    int count = text.codePointCount(0, text.length());
    int[] codePoints = new int[count];
    int[] offsets = new int[count];
    int index = 0;
    for (int offset = 0; offset < text.length(); ) {
      int codePoint = text.codePointAt(offset);
      codePoints[index] = fold(codePoint);
      offsets[index] = offset;
      index++;
      offset += Character.charCount(codePoint);
    }
    return new FoldedText(codePoints, offsets);
  }

  /** Locale-independent, length-preserving case folding of a single code point. */
  static int fold(int codePoint) {
    return Character.toLowerCase(Character.toUpperCase(codePoint));
  }

  int length() {
    return codePoints.length;
  }

  int at(int index) {
    return codePoints[index];
  }

  int offset(int index) {
    return offsets[index];
  }
}
