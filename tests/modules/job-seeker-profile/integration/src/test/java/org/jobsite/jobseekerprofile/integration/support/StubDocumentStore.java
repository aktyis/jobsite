package org.jobsite.jobseekerprofile.integration.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.DocumentStore;
import org.jobsite.documentlanguage.contracts.api.SignedUrlView;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;

/**
 * BC-03 {@code DocumentStore} stub: keeps the document metadata in memory, signs URLs as {@code
 * https://files.test/<id>?ttl=<s>} and answers the BC-03 package policies (CV: PDF/DOCX/TXT 5 MB;
 * SUPPLEMENTARY_DOCUMENT: PDF/JPEG/PNG 5 MB). It can be switched to unavailable.
 */
public final class StubDocumentStore implements DocumentStore {

  public static final String PDF = "application/pdf";
  public static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  public static final String TXT = "text/plain";
  public static final String PNG = "image/png";
  public static final String JPEG = "image/jpeg";
  public static final long FIVE_MB = 5L * 1024 * 1024;

  private final Clock clock;
  private final Map<DocumentId, StoredDocumentView> documents = new ConcurrentHashMap<>();
  private final List<DocumentId> deleted = new CopyOnWriteArrayList<>();
  private volatile boolean unavailable;

  public StubDocumentStore(Clock clock) {
    this.clock = clock;
  }

  public void setUnavailable(boolean value) {
    unavailable = value;
  }

  public List<DocumentId> deleted() {
    return List.copyOf(deleted);
  }

  private static Error unavailableError() {
    return Error.unavailable("DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE", "stub outage");
  }

  @Override
  public Result<StoredDocumentView> store(StoreDocumentRequest request) {
    if (unavailable) {
      return Result.failure(unavailableError());
    }
    try {
      request.content().readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    StoredDocumentView view =
        new StoredDocumentView(
            new DocumentId(UUID.randomUUID()),
            request.ownerType(),
            request.ownerId(),
            request.purpose(),
            request.originalFilename(),
            request.declaredContentType(),
            request.sizeBytes(),
            clock.instant());
    documents.put(view.documentId(), view);
    return Result.success(view);
  }

  @Override
  public Optional<StoredDocumentView> find(DocumentId id) {
    return Optional.ofNullable(documents.get(id));
  }

  @Override
  public Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl) {
    if (unavailable) {
      return Result.failure(unavailableError());
    }
    return Result.success(
        new SignedUrlView(
            URI.create("https://files.test/" + id.value() + "?ttl=" + ttl.toSeconds()),
            clock.instant().plus(ttl)));
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    throw new UnsupportedOperationException("not used by BC-04");
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    documents.remove(id);
    deleted.add(id);
    return Result.success();
  }

  @Override
  public UploadPolicyView uploadPolicy(DocumentPurpose purpose) {
    return switch (purpose) {
      case CV ->
          new UploadPolicyView(
              purpose,
              List.of(PDF, DOCX, TXT),
              List.of("pdf", "docx", "txt"),
              FIVE_MB,
              null,
              false);
      case SUPPLEMENTARY_DOCUMENT ->
          new UploadPolicyView(
              purpose, List.of(PDF, JPEG, PNG), List.of("pdf", "jpg", "png"), FIVE_MB, null, false);
      default -> throw new UnsupportedOperationException("not used by BC-04: " + purpose);
    };
  }
}
