package fzmark.domain.bookmark;

/** The user-editable parts of a bookmark. */
public enum BookmarkField {
  URL("URL"),
  NAME("Name"),
  TAGS("Tags");

  private final String label;

  BookmarkField(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
