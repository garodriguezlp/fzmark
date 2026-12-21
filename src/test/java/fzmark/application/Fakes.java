package fzmark.application;

import fzmark.application.port.BookmarkStore;
import fzmark.application.port.BrowserLauncher;
import fzmark.application.port.ClipboardSupport;
import fzmark.application.port.EditorLauncher;
import fzmark.application.port.PlatformException;
import fzmark.application.port.Revision;
import fzmark.application.port.StoreException;
import fzmark.application.port.StoreSnapshot;
import fzmark.domain.bookmark.Bookmark;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** In-memory ports for application tests. */
final class Fakes {
  private Fakes() {}

  static final class Store implements BookmarkStore {
    List<Bookmark> bookmarks = new ArrayList<>();
    int revision;
    Optional<String> readOnly = Optional.empty();
    StoreException failLoad;
    StoreException failWrite;
    int writes;
    boolean initialized;

    @Override
    public StoreSnapshot load() throws StoreException {
      if (failLoad != null) {
        throw failLoad;
      }
      return new StoreSnapshot(bookmarks, new Revision("r" + revision), readOnly);
    }

    @Override
    public StoreSnapshot replace(List<Bookmark> next, Revision expected) throws StoreException {
      if (failWrite != null) {
        throw failWrite;
      }
      if (!expected.equals(new Revision("r" + revision))) {
        throw new StoreException(StoreException.Kind.CONFLICT, "The file changed.");
      }
      bookmarks = new ArrayList<>(next);
      revision++;
      writes++;
      return load();
    }

    @Override
    public void initializeIfMissing() {
      initialized = true;
    }

    @Override
    public String location() {
      return "/tmp/bookmarks.json";
    }

    /** Simulates another process editing the file. */
    void externalEdit() {
      revision++;
    }
  }

  static final class Platform implements BrowserLauncher, ClipboardSupport, EditorLauncher {
    final List<String> opened = new ArrayList<>();
    final List<String> copied = new ArrayList<>();
    int editorOpens;
    PlatformException failure;
    boolean terminal;

    @Override
    public void open(String url) throws PlatformException {
      if (failure != null) {
        throw failure;
      }
      opened.add(url);
    }

    @Override
    public void copy(String text) throws PlatformException {
      if (failure != null) {
        throw failure;
      }
      copied.add(text);
    }

    @Override
    public void open() throws PlatformException {
      if (failure != null) {
        throw failure;
      }
      editorOpens++;
    }

    @Override
    public boolean usesTerminal() {
      return terminal;
    }
  }
}
