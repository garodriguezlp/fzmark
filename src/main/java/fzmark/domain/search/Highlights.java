package fzmark.domain.search;

import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Matched character offsets per field, in original-string UTF-16 offsets (start of each matched
 * code point). Rendering decides how to show them; search never knows about layout.
 */
public final class Highlights {
  public static final Highlights NONE = new Highlights(Map.of());
  private final Map<FieldRef, BitSet> offsets;

  private Highlights(Map<FieldRef, BitSet> offsets) {
    this.offsets = offsets;
  }

  public boolean isMatched(FieldRef field, int offset) {
    BitSet set = offsets.get(field);
    return set != null && offset >= 0 && set.get(offset);
  }

  public boolean hasMatch(FieldRef field) {
    return offsets.containsKey(field);
  }

  /** Whether any matched offset lies outside {@code [start, end)} of the field. */
  public boolean hasMatchOutside(FieldRef field, int start, int end) {
    BitSet set = offsets.get(field);
    if (set == null) {
      return false;
    }
    int first = set.nextSetBit(0);
    return first >= 0 && (first < start || set.length() > end);
  }

  public Set<FieldRef> fields() {
    return Collections.unmodifiableSet(offsets.keySet());
  }

  static final class Builder {
    private final Map<FieldRef, BitSet> offsets = new HashMap<>();

    void add(FieldRef field, int[] matched) {
      BitSet set = offsets.computeIfAbsent(field, ignored -> new BitSet());
      for (int offset : matched) {
        set.set(offset);
      }
    }

    Highlights build() {
      return offsets.isEmpty() ? NONE : new Highlights(Map.copyOf(offsets));
    }
  }
}
