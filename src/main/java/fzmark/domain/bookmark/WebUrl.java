package fzmark.domain.bookmark;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;

/**
 * Generic validation and derivation for absolute HTTP/HTTPS URLs using standard URI parsing only.
 * There is no network access, no canonicalization and no site-specific logic.
 */
public final class WebUrl {
  private WebUrl() {}

  /** Validates {@code url} exactly as given; callers trim accidental outer whitespace first. */
  public static void validate(String url) {
    if (url == null || url.isEmpty()) {
      throw invalid("is required");
    }
    if (TextRules.containsControl(url)) {
      throw invalid("must not contain control characters or line breaks");
    }
    if (!url.equals(url.strip())) {
      throw invalid("must not start or end with whitespace");
    }
    URI uri = parse(url);
    String scheme = uri.getScheme();
    if (scheme == null || uri.isOpaque()) {
      throw invalid("must be an absolute http:// or https:// URL");
    }
    String lower = scheme.toLowerCase(Locale.ROOT);
    if (!lower.equals("http") && !lower.equals("https")) {
      throw invalid("must use http or https");
    }
    String authority = uri.getRawAuthority();
    if (authority == null || authority.isEmpty()) {
      throw invalid("must include a host");
    }
    if (authority.contains("@")) {
      throw invalid("must not embed user credentials");
    }
    if (host(uri).isEmpty()) {
      throw invalid("must include a host");
    }
    if (uri.getHost() == null && !validRegistryAuthority(authority)) {
      throw invalid("must have a numeric port after the host");
    }
  }

  /** Registry-based authorities keep internal names; only an optional numeric port is checked. */
  private static boolean validRegistryAuthority(String authority) {
    if (authority.startsWith("[")) {
      int end = authority.indexOf(']');
      return end > 0 && validPort(authority.substring(end + 1));
    }
    int colon = authority.indexOf(':');
    return colon < 0 || validPort(authority.substring(colon));
  }

  private static boolean validPort(String suffix) {
    return suffix.isEmpty() || (suffix.startsWith(":")
        && suffix.substring(1).chars().allMatch(c -> c >= '0' && c <= '9'));
  }

  /** The host as written (without port), derived for display and sorting only. */
  public static String host(String url) {
    return host(parse(Objects.requireNonNull(url)));
  }

  /** The authority as written ({@code host[:port]}), derived for display only. */
  public static String authority(String url) {
    String authority = parse(url).getRawAuthority();
    return authority == null ? "" : authority;
  }

  /**
   * Character offset in {@code url} where the part after the authority begins (path, query or
   * fragment), or {@code url.length()} when there is none.
   */
  public static int afterAuthorityOffset(String url) {
    int schemeEnd = url.indexOf("://");
    if (schemeEnd < 0) {
      return url.length();
    }
    int start = schemeEnd + 3;
    for (int i = start; i < url.length(); i++) {
      char c = url.charAt(i);
      if (c == '/' || c == '?' || c == '#') {
        return i;
      }
    }
    return url.length();
  }

  private static String host(URI uri) {
    if (uri.getHost() != null) {
      return uri.getHost();
    }
    // Registry-based authorities (for example internal names with underscores) have no parsed
    // host; derive it generically from the raw authority.
    String authority = uri.getRawAuthority();
    if (authority == null) {
      return "";
    }
    if (authority.startsWith("[")) {
      int end = authority.indexOf(']');
      return end < 0 ? "" : authority.substring(0, end + 1);
    }
    int colon = authority.lastIndexOf(':');
    return colon < 0 ? authority : authority.substring(0, colon);
  }

  private static URI parse(String url) {
    try {
      return new URI(url);
    } catch (URISyntaxException ex) {
      throw invalid("is not a valid URL (check spaces or unsupported characters)");
    }
  }

  private static InvalidBookmarkException invalid(String rule) {
    return new InvalidBookmarkException(BookmarkField.URL, "URL " + rule + ".");
  }
}
