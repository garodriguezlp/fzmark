package fzmark.adapter.platform;

import java.util.Locale;

/** The host operating system families with different launch conventions. */
public enum OperatingSystem {
  WINDOWS, MACOS, OTHER;

  public static OperatingSystem current() {
    return from(System.getProperty("os.name", ""));
  }

  static OperatingSystem from(String osName) {
    String name = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    if (name.startsWith("windows")) {
      return WINDOWS;
    }
    if (name.contains("mac") || name.contains("darwin")) {
      return MACOS;
    }
    return OTHER;
  }
}
