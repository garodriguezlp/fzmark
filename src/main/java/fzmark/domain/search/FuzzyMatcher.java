package fzmark.domain.search;

import java.util.Optional;

/**
 * Uniform matcher applied identically to every searchable field. A term matches only when it
 * occurs as one contiguous run of characters (case- and accent-insensitively); scattered
 * characters never match. Scores prefer, in order: exact field match, prefix, then substring,
 * favoring word-boundary starts and earlier positions.
 */
final class FuzzyMatcher {
  static final int EXACT = 10_000;
  static final int PREFIX = 8_000;
  static final int SUBSTRING = 6_000;
  private static final int BOUNDARY_BONUS = 400;
  private static final int MAX_START_PENALTY = 500;

  private FuzzyMatcher() {}

  static Optional<TermMatch> match(int[] term, FoldedText text) {
    if (term.length == 0 || term.length > text.length()) {
      return Optional.empty();
    }
    int substring = indexOf(term, text, 0);
    return substring < 0 ? Optional.empty() : Optional.of(contiguous(term, text, substring));
  }

  private static TermMatch contiguous(int[] term, FoldedText text, int start) {
    // Prefer a later occurrence that starts at a word boundary over an earlier mid-word one.
    int best = start;
    for (int candidate = start; candidate >= 0 && !isBoundary(text, best);
        candidate = indexOf(term, text, candidate + 1)) {
      if (isBoundary(text, candidate)) {
        best = candidate;
      }
    }
    int score;
    if (best == 0 && term.length == text.length()) {
      score = EXACT;
    } else if (best == 0) {
      score = PREFIX;
    } else {
      score = SUBSTRING - startPenalty(best) + (isBoundary(text, best) ? BOUNDARY_BONUS : 0);
    }
    int[] positions = new int[term.length];
    for (int i = 0; i < term.length; i++) {
      positions[i] = best + i;
    }
    return TermMatch.of(score, positions, text);
  }

  private static int indexOf(int[] term, FoldedText text, int from) {
    outer:
    for (int i = from; i <= text.length() - term.length; i++) {
      for (int j = 0; j < term.length; j++) {
        if (text.at(i + j) != term[j]) {
          continue outer;
        }
      }
      return i;
    }
    return -1;
  }

  private static boolean isBoundary(FoldedText text, int index) {
    return index == 0 || !Character.isLetterOrDigit(text.at(index - 1));
  }

  private static int startPenalty(int start) {
    return Math.min(MAX_START_PENALTY, start * 5);
  }
}
