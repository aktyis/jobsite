package org.jobsite.documentlanguage.acceptance.support;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.port.BlobStorage;

/**
 * In-memory {@link BlobStorage} (package §13.2 double) that can be told to fail. Failures are
 * reported with a test-only code, so the tests prove that DLS answers with its own {@code
 * DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE} (plan S2/S4/S7: "a failure returns STORAGE_UNAVAILABLE").
 * Delete is idempotent: a missing key is a success (package §5.1).
 */
public final class InMemoryBlobStorage implements BlobStorage {

  /** Code of the failures this fake returns; never expected from DLS itself. */
  public static final String FAKE_FAILURE_CODE = "TEST_BLOB_STORE_DOWN";

  private final Map<String, byte[]> blobs = new LinkedHashMap<>();
  private final AtomicInteger puts = new AtomicInteger();
  private final AtomicInteger deletes = new AtomicInteger();
  private volatile boolean failPuts;
  private volatile boolean failGets;
  private volatile int failDeletesAfter = -1;

  @Override
  public Result<StorageKey> put(
      StorageKey key, InputStream content, long sizeBytes, String contentType) {
    if (failPuts) {
      return Result.failure(Error.unavailable(FAKE_FAILURE_CODE, "blob store down (test)"));
    }
    byte[] bytes;
    try (content) {
      bytes = content.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    synchronized (blobs) {
      blobs.put(key.value(), bytes);
    }
    puts.incrementAndGet();
    return Result.success(key);
  }

  @Override
  public Result<InputStream> get(StorageKey key) {
    if (failGets) {
      return Result.failure(Error.unavailable(FAKE_FAILURE_CODE, "blob store down (test)"));
    }
    byte[] bytes;
    synchronized (blobs) {
      bytes = blobs.get(key.value());
    }
    if (bytes == null) {
      return Result.failure(Error.notFound("TEST_BLOB_MISSING", "no blob (test)"));
    }
    return Result.success(new ByteArrayInputStream(bytes));
  }

  @Override
  public Result<Void> delete(StorageKey key) {
    if (failDeletesAfter >= 0 && deletes.get() >= failDeletesAfter) {
      return Result.failure(Error.unavailable(FAKE_FAILURE_CODE, "blob store down (test)"));
    }
    synchronized (blobs) {
      blobs.remove(key.value());
    }
    deletes.incrementAndGet();
    return Result.success();
  }

  /** Every put fails from now on (or works again with {@code false}). */
  public void failPuts(boolean fail) {
    this.failPuts = fail;
  }

  /** Every get fails from now on (or works again with {@code false}). */
  public void failGets(boolean fail) {
    this.failGets = fail;
  }

  /** Deletes succeed {@code okCount} more times, then fail; {@code -1} = never fail. */
  public void failDeletesAfter(int okCount) {
    this.failDeletesAfter = okCount < 0 ? -1 : deletes.get() + okCount;
  }

  public int putCount() {
    return puts.get();
  }

  public boolean contains(StorageKey key) {
    synchronized (blobs) {
      return blobs.containsKey(key.value());
    }
  }

  public byte[] bytes(StorageKey key) {
    synchronized (blobs) {
      return blobs.get(key.value()).clone();
    }
  }

  public Set<String> keys() {
    synchronized (blobs) {
      return Set.copyOf(blobs.keySet());
    }
  }

  public int size() {
    synchronized (blobs) {
      return blobs.size();
    }
  }
}
