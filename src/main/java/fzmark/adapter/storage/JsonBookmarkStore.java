package fzmark.adapter.storage;

import fzmark.application.port.BookmarkStore;
import fzmark.application.port.Revision;
import fzmark.application.port.StoreException;
import fzmark.application.port.StoreSnapshot;
import fzmark.domain.bookmark.Bookmark;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Stores bookmarks in one pretty-printed UTF-8 JSON file.
 *
 * <p>Writes follow a conservative sequence: take the sibling {@code .lock} (coordinates fzmark
 * instances only), re-read and verify the current bytes still match the expected revision,
 * validate them, write the candidate to a temporary file in the same directory, force it to
 * disk, keep the previous valid bytes as {@code .bak}, then atomically replace the primary file
 * where the filesystem supports it. Invalid or unreadable files are never overwritten.
 */
public final class JsonBookmarkStore implements BookmarkStore {
  private static final Duration LOCK_TIMEOUT = Duration.ofSeconds(5);
  private final Path file;

  public JsonBookmarkStore(Path file) {
    this.file = Objects.requireNonNull(file).toAbsolutePath().normalize();
  }

  public Path file() {
    return file;
  }

  @Override
  public String location() {
    return file.toString();
  }

  @Override
  public StoreSnapshot load() throws StoreException {
    Optional<byte[]> bytes = read();
    if (bytes.isEmpty()) {
      return StoreSnapshot.writable(List.of(), Revision.ABSENT);
    }
    BookmarkDocument.Parsed parsed = BookmarkDocument.parse(bytes.get());
    return new StoreSnapshot(parsed.bookmarks(), revision(bytes.get()), parsed.readOnlyReason());
  }

  @Override
  public StoreSnapshot replace(List<Bookmark> bookmarks, Revision expected)
      throws StoreException {
    Objects.requireNonNull(expected);
    createParentDirectory();
    try (FileChannel lockChannel = FileChannel.open(lockFile(), StandardOpenOption.CREATE,
            StandardOpenOption.WRITE);
        FileLock ignored = acquire(lockChannel)) {
      Optional<byte[]> current = read();
      Revision actual = current.map(JsonBookmarkStore::revision).orElse(Revision.ABSENT);
      if (!actual.equals(expected)) {
        throw new StoreException(StoreException.Kind.CONFLICT,
            "The bookmark file changed since it was loaded. Reload, then try again.");
      }
      if (current.isPresent()) {
        Optional<String> readOnly = BookmarkDocument.parse(current.get()).readOnlyReason();
        if (readOnly.isPresent()) {
          throw new StoreException(StoreException.Kind.READ_ONLY, readOnly.get());
        }
      }
      byte[] candidate = BookmarkDocument.serialize(bookmarks);
      List<Bookmark> roundTrip = BookmarkDocument.parse(candidate).bookmarks();
      if (!roundTrip.equals(List.copyOf(bookmarks))) {
        throw new StoreException(StoreException.Kind.IO,
            "Refusing to save: the serialized bookmarks did not round-trip exactly.");
      }
      Path staged = stage(file, candidate);
      try {
        // A manual editor ignores the lock, so verify the primary once more as late as possible.
        Optional<byte[]> latest = read();
        if (!sameBytes(current, latest)) {
          throw new StoreException(StoreException.Kind.CONFLICT,
              "The bookmark file changed since it was loaded. Reload, then try again.");
        }
        if (latest.isPresent()) {
          writeReplacing(backupFile(), latest.get());
        }
        publishReplacing(staged, file);
      } finally {
        Files.deleteIfExists(staged);
      }
      return StoreSnapshot.writable(roundTrip, revision(candidate));
    } catch (IOException ex) {
      throw new StoreException(StoreException.Kind.IO,
          "Could not save the bookmark file (" + ex.getClass().getSimpleName() + ").", ex);
    }
  }

  @Override
  public void initializeIfMissing() throws StoreException {
    if (Files.exists(file)) {
      return;
    }
    createParentDirectory();
    try (FileChannel lockChannel = FileChannel.open(lockFile(), StandardOpenOption.CREATE,
            StandardOpenOption.WRITE);
        FileLock ignored = acquire(lockChannel)) {
      if (!Files.exists(file)) {
        writeNew(file, BookmarkDocument.EMPTY.getBytes(java.nio.charset.StandardCharsets.UTF_8));
      }
    } catch (FileAlreadyExistsException ex) {
      // Created concurrently; the existing file is left untouched.
    } catch (IOException ex) {
      throw new StoreException(StoreException.Kind.IO,
          "Could not create the bookmark file (" + ex.getClass().getSimpleName() + ").", ex);
    }
  }

  Path lockFile() {
    return file.resolveSibling(file.getFileName() + ".lock");
  }

  Path backupFile() {
    return file.resolveSibling(file.getFileName() + ".bak");
  }

  private Optional<byte[]> read() throws StoreException {
    try {
      return Optional.of(Files.readAllBytes(file));
    } catch (NoSuchFileException ex) {
      return Optional.empty();
    } catch (IOException ex) {
      throw new StoreException(StoreException.Kind.IO,
          "Could not read the bookmark file (" + ex.getClass().getSimpleName() + ").", ex);
    }
  }

  private void createParentDirectory() throws StoreException {
    Path parent = file.getParent();
    if (parent == null || Files.isDirectory(parent)) {
      return;
    }
    try {
      Files.createDirectories(parent);
      restrict(parent, "rwx------");
    } catch (IOException ex) {
      throw new StoreException(StoreException.Kind.IO,
          "Could not create the bookmark directory (" + ex.getClass().getSimpleName() + ").", ex);
    }
  }

  private static FileLock acquire(FileChannel channel) throws IOException, StoreException {
    long deadline = System.nanoTime() + LOCK_TIMEOUT.toNanos();
    while (true) {
      try {
        FileLock lock = channel.tryLock();
        if (lock != null) {
          return lock;
        }
      } catch (OverlappingFileLockException ex) {
        // Held by another thread of this process; wait like any other writer.
      }
      if (System.nanoTime() > deadline) {
        throw new StoreException(StoreException.Kind.IO,
            "Another fzmark process is writing the bookmark file. Try again.");
      }
      try {
        Thread.sleep(50);
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new StoreException(StoreException.Kind.IO, "Interrupted while waiting to save.");
      }
    }
  }

  private static boolean sameBytes(Optional<byte[]> left, Optional<byte[]> right) {
    return left.isPresent() == right.isPresent()
        && (left.isEmpty() || java.util.Arrays.equals(left.get(), right.get()));
  }

  /** Writes to a same-directory temporary file, forces it, then moves it over {@code target}. */
  private static void writeReplacing(Path target, byte[] bytes) throws IOException {
    Path temp = stage(target, bytes);
    try {
      publishReplacing(temp, target);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  /** Fully writes and forces {@code bytes} to a new temporary file beside {@code target}. */
  private static Path stage(Path target, byte[] bytes) throws IOException {
    Path temp = Files.createTempFile(target.getParent(), "." + target.getFileName() + "-", ".tmp");
    try {
      restrict(temp, "rw-------");
      try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE,
          StandardOpenOption.TRUNCATE_EXISTING)) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) {
          channel.write(buffer);
        }
        channel.force(true);
      }
      return temp;
    } catch (IOException | RuntimeException ex) {
      Files.deleteIfExists(temp);
      throw ex;
    }
  }

  private static void publishReplacing(Path temp, Path target) throws IOException {
    try {
      Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException ex) {
      // Same-directory moves are atomic on mainstream filesystems; otherwise fall back to a
      // plain replace. The .bak copy written beforehand still holds the previous content.
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  /** Publishes a fully written file without ever replacing an existing {@code target}. */
  private static void writeNew(Path target, byte[] bytes) throws IOException {
    Path temp = stage(target, bytes);
    try {
      Files.move(temp, target);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  private static void restrict(Path path, String permissions) {
    try {
      Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
    } catch (UnsupportedOperationException | IOException ex) {
      // Non-POSIX filesystems (Windows) keep their inherited ACLs.
    }
  }

  static Revision revision(byte[] bytes) {
    try {
      return new Revision(HexFormat.of().formatHex(
          MessageDigest.getInstance("SHA-256").digest(bytes)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is required by every Java platform", ex);
    }
  }
}
