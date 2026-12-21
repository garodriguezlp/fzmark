package fzmark.application.port;

/** Places exact text on the system clipboard. */
@FunctionalInterface
public interface ClipboardSupport {
  void copy(String text) throws PlatformException;
}
