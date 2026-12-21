package fzmark.application.port;

/** Opens one complete, validated URL in the user's default browser. */
@FunctionalInterface
public interface BrowserLauncher {
  void open(String url) throws PlatformException;
}
