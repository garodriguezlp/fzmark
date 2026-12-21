package fzmark.domain.search;

import java.util.Optional;

/**
 * Uniform fuzzy matcher applied identically to every searchable field. A term matches when its
 * characters occur in order (case-insensitively). Scores prefer, in order: exact field match,
 * prefix, contiguous substring, then compact subsequences, penalizing gaps and late starts.
 * It is an explicitly specified matcher, not an fzf clone.
 */
final class FuzzyMatcher {
  static final int EXACT = 10_000;
  static final int PREFIX = 8_000;
  static final int SUBSTRING = 6_000;
  static final int SUBSEQUENCE = 3_000;
  private static final int BOUNDARY_BONUS = 400;
  private static final int MAX_START_PENALTY = 500;
  private static final int GAP_PENALTY = 40;

  private FuzzyMatcher() {}

  static Optional<TermMatch> match(int[] term, FoldedText text) {
    if (term.length == 0 || term.length > text.length()) {
      return Optional.empty();
    }
    int substring = indexOf(term, text, 0);
    if (substring >= 0) {
      return Optional.of(contiguous(term, text, substring));
    }
    return subsequence(term, text);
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

  /**
   * Finds the leftmost in-order occurrence, then scans backward from its end to tighten the
   * window, giving a compact alignment in linear time.
   */
  private static Optional<TermMatch> subsequence(int[] term, FoldedText text) {
    int t = 0;
    int end = -1;
    for (int i = 0; i < text.length(); i++) {
      if (text.at(i) == term[t] && ++t == term.length) {
        end = i;
        break;
      }
    }
    if (end < 0) {
      return Optional.empty();
    }
    int[] positions = new int[term.length];
    t = term.length - 1;
    for (int i = end; i >= 0 && t >= 0; i--) {
      if (text.at(i) == term[t]) {
        positions[t--] = i;
      }
    }
    int gaps = positions[term.length - 1] - positions[0] + 1 - term.length;
    int boundaries = 0;
    for (int position : positions) {
      if (isBoundary(text, position)) {
        boundaries++;
      }
    }
    int score = SUBSEQUENCE - Math.min(SUBSEQUENCE - 1, gaps * GAP_PENALTY)
        - startPenalty(positions[0]) / 2 + Math.min(boundaries, 3) * (BOUNDARY_BONUS / 4);
    return Optional.of(TermMatch.of(Math.max(1, Math.min(score, SUBSTRING - 1)), positions, text));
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
