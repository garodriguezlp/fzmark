package fzmark.domain.search;

/** One term's match in one field: a score and the original-string offsets it covers. */
record TermMatch(int score, int[] offsets, boolean contiguous) {
  static TermMatch of(int score, int[] codePointPositions, FoldedText text) {
    int[] offsets = new int[codePointPositions.length];
    for (int i = 0; i < offsets.length; i++) {
      offsets[i] = text.offset(codePointPositions[i]);
    }
    boolean contiguous = codePointPositions[codePointPositions.length - 1] - codePointPositions[0]
        == codePointPositions.length - 1;
    return new TermMatch(score, offsets, contiguous);
  }
}
