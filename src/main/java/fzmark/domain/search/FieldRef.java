package fzmark.domain.search;

/** A searchable field of a bookmark: the URL, the name, or one tag by index. */
public record FieldRef(Kind kind, int tagIndex) {
  public enum Kind { URL, NAME, TAG }

  public static final FieldRef URL = new FieldRef(Kind.URL, -1);
  public static final FieldRef NAME = new FieldRef(Kind.NAME, -1);

  public static FieldRef tag(int index) {
    if (index < 0) {
      throw new IllegalArgumentException("tag index");
    }
    return new FieldRef(Kind.TAG, index);
  }
}
