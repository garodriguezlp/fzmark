package fzmark.domain.bookmark;

import java.util.Objects;

/**
 * Exact bookmark identity: the complete stored URL, compared character for character. No
 * canonicalization, decoding or case folding is ever applied to a key.
 */
public record BookmarkKey(String url) {
  public BookmarkKey {
    Objects.requireNonNull(url);
  }

  @Override
  public String toString() {
    return "BookmarkKey[redacted]";
  }
}
