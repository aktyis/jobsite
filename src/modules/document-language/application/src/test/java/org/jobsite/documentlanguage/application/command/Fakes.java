package org.jobsite.documentlanguage.application.command;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.StorageKey;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.ContentTypeDetector;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/** Builder-owned doubles for the application unit tests (the locked fakes are not reused). */
final class Fakes {

  private Fakes() {}

  static IdGenerator ids() {
    AtomicLong n = new AtomicLong(1);
    return () -> new UUID(0x0000000000004000L, 0x8000000000000000L | n.getAndIncrement());
  }

  /** Detects PDF ({@code %PDF}) and otherwise plain text. */
  static final class Detector implements ContentTypeDetector {
    @Override
    public String detect(InputStream content) {
      try {
        byte[] head = content.readNBytes(4);
        return new String(head, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF")
            ? "application/pdf"
            : "text/plain";
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }

  /** Repository that keeps deleted rows and implements {@code findAllByOwner}. */
  static class Repo implements StoredDocumentRepository {
    final Map<DocumentId, StoredDocument> rows = new LinkedHashMap<>();
    final List<Collection<StoredDocument>> saveAllCalls = new ArrayList<>();
    RuntimeException failSave;

    @Override
    public void save(StoredDocument document) {
      if (failSave != null) {
        throw failSave;
      }
      rows.put(document.id(), document);
    }

    @Override
    public void saveAll(Collection<StoredDocument> documents) {
      saveAllCalls.add(List.copyOf(documents));
      documents.forEach(d -> rows.put(d.id(), d));
    }

    @Override
    public Optional<StoredDocument> findById(DocumentId id) {
      return Optional.ofNullable(rows.get(id));
    }

    @Override
    public List<StoredDocument> findUndeletedByOwner(OwnerRef owner) {
      return findAllByOwner(owner).stream().filter(d -> !d.isDeleted()).toList();
    }

    @Override
    public List<StoredDocument> findAllByOwner(OwnerRef owner) {
      return rows.values().stream().filter(d -> d.owner().equals(owner)).toList();
    }
  }

  /** Blob store recording deletes; can fail deletes or throw. */
  static final class Blobs implements BlobStorage {
    final Map<String, byte[]> blobs = new LinkedHashMap<>();
    final List<String> deletes = new ArrayList<>();
    boolean failDeletes;
    boolean throwOnDelete;

    @Override
    public Result<StorageKey> put(
        StorageKey key, InputStream content, long sizeBytes, String contentType) {
      try {
        blobs.put(key.value(), content.readAllBytes());
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      return Result.success(key);
    }

    @Override
    public Result<InputStream> get(StorageKey key) {
      byte[] b = blobs.get(key.value());
      return b == null
          ? Result.failure(Error.notFound("TEST_MISSING", "missing"))
          : Result.success(new ByteArrayInputStream(b));
    }

    @Override
    public Result<Void> delete(StorageKey key) {
      deletes.add(key.value());
      if (throwOnDelete) {
        throw new IllegalStateException("delete exploded (test)");
      }
      if (failDeletes) {
        return Result.failure(Error.unavailable("TEST_DOWN", "down"));
      }
      blobs.remove(key.value());
      return Result.success();
    }
  }
}
