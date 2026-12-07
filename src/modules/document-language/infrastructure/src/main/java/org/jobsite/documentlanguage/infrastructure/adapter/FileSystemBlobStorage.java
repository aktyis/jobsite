package org.jobsite.documentlanguage.infrastructure.adapter;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Local file store under {@code jobsite.storage.root} (Foundations §7.3 "LocalFileDocumentStore",
 * dev/test default). Writes go to a temporary file first and are moved into place atomically. At
 * most {@code sizeBytes} are written; a shorter stream fails the put.
 */
public class FileSystemBlobStorage implements BlobStorage {

  private static final Logger LOG = LoggerFactory.getLogger(FileSystemBlobStorage.class);

  private final Path root;

  public FileSystemBlobStorage(Path root) {
    try {
      this.root = Files.createDirectories(root.toAbsolutePath().normalize());
    } catch (IOException e) {
      throw new IllegalStateException("cannot create document storage root " + root, e);
    }
  }

  @Override
  public Result<StorageKey> put(
      StorageKey key, InputStream content, long sizeBytes, String contentType) {
    Path target = resolve(key);
    try (content) {
      Files.createDirectories(target.getParent());
      Path tmp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
      try {
        long copied = copyAtMost(content, tmp, sizeBytes);
        if (copied != sizeBytes) {
          LOG.warn("file store put failed: size mismatch");
          return Result.failure(DocumentLanguageErrors.storageUnavailable());
        }
        Files.move(
            tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } finally {
        Files.deleteIfExists(tmp);
      }
      return Result.success(key);
    } catch (IOException e) {
      LOG.warn("file store put failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  @Override
  public Result<InputStream> get(StorageKey key) {
    try {
      return Result.success(Files.newInputStream(resolve(key)));
    } catch (NoSuchFileException e) {
      return Result.failure(
          Error.notFound("DOCUMENT_LANGUAGE_BLOB_MISSING", "The stored file is missing."));
    } catch (IOException e) {
      LOG.warn("file store get failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  @Override
  public Result<Void> delete(StorageKey key) {
    try {
      Files.deleteIfExists(resolve(key));
      return Result.success();
    } catch (IOException e) {
      LOG.warn("file store delete failed: {}", e.getClass().getName());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
  }

  /** Copies at most {@code limit} bytes, like the S3 adapter (code review N-4). */
  private static long copyAtMost(InputStream in, Path target, long limit) throws IOException {
    long total = 0;
    byte[] buf = new byte[8192];
    try (OutputStream out = Files.newOutputStream(target)) {
      while (total < limit) {
        int n = in.read(buf, 0, (int) Math.min(buf.length, limit - total));
        if (n < 0) {
          break;
        }
        out.write(buf, 0, n);
        total += n;
      }
    }
    return total;
  }

  Path resolve(StorageKey key) {
    Path p = root.resolve(key.value()).normalize();
    if (!p.startsWith(root) || p.equals(root)) {
      throw new IllegalArgumentException("storage key escapes the storage root");
    }
    return p;
  }
}
