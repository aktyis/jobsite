package org.jobsite.applicationtracking.integration.support;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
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
 * Fake of the BC-03 {@link DocumentStore} contract; only {@code signedUrl} is implemented. A
 * registered document answers its URL, an unknown one {@code DOCUMENT_LANGUAGE_NOT_FOUND} (the CV
 * was deleted later; slice plan G3), and a document marked down {@code
 * DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE}. Every call is recorded.
 */
public final class FakeUpstreamDocumentStore implements DocumentStore {

  /** One recorded call. */
  public record Call(DocumentId document, Duration ttl) {}

  private static final Map<DocumentId, URI> URLS = new ConcurrentHashMap<>();
  private static final Map<DocumentId, Boolean> STORAGE_DOWN = new ConcurrentHashMap<>();
  private static final List<Call> CALLS = Collections.synchronizedList(new ArrayList<>());

  public static void reset() {
    URLS.clear();
    STORAGE_DOWN.clear();
    CALLS.clear();
  }

  public void put(DocumentId document, URI url) {
    URLS.put(document, url);
  }

  public void storageDown(DocumentId document) {
    STORAGE_DOWN.put(document, true);
  }

  public List<Call> calls() {
    synchronized (CALLS) {
      return List.copyOf(CALLS);
    }
  }

  @Override
  public Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl) {
    CALLS.add(new Call(id, ttl));
    if (STORAGE_DOWN.containsKey(id)) {
      return Result.failure(
          Error.unavailable("DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE", "storage unavailable"));
    }
    URI url = URLS.get(id);
    if (url == null) {
      return Result.failure(Error.notFound("DOCUMENT_LANGUAGE_NOT_FOUND", "document not found"));
    }
    return Result.success(new SignedUrlView(url, java.time.Instant.now().plus(ttl)));
  }

  @Override
  public Result<StoredDocumentView> store(StoreDocumentRequest request) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Optional<StoredDocumentView> find(DocumentId id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    throw new UnsupportedOperationException();
  }

  @Override
  public UploadPolicyView uploadPolicy(DocumentPurpose purpose) {
    throw new UnsupportedOperationException();
  }
}
