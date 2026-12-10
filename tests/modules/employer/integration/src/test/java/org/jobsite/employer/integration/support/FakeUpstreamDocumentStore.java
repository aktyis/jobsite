package org.jobsite.employer.integration.support;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
 * Fake of the BC-03 {@link DocumentStore} contract with the BC-03 upload policies for the three
 * company purposes (G-XQ-21). It records store requests and deletes; failures are programmable with
 * BC-03 codes so the adapter's mapping is observable (Q-BC05-P11).
 */
public final class FakeUpstreamDocumentStore implements DocumentStore {

  public static final long MB = 1024L * 1024L;
  public static final String PUBLIC_BASE = "https://public.dls.test/";
  public static final String SIGNED_BASE = "https://signed.dls.test/";

  private final Clock clock;
  private final Map<DocumentId, StoredDocumentView> stored = new ConcurrentHashMap<>();
  private final List<StoreDocumentRequest> requests = new ArrayList<>();
  private final List<DocumentId> deleted = new ArrayList<>();
  private final List<Duration> signedTtls = new ArrayList<>();
  private volatile Error storeFailure;
  private volatile Error signedUrlFailure;
  private volatile RuntimeException policyException;

  public FakeUpstreamDocumentStore(Clock clock) {
    this.clock = clock;
  }

  @Override
  public Result<StoredDocumentView> store(StoreDocumentRequest request) {
    synchronized (this) {
      requests.add(request);
    }
    if (storeFailure != null) {
      return Result.failure(storeFailure);
    }
    DocumentId id = new DocumentId(UUID.randomUUID());
    StoredDocumentView view =
        new StoredDocumentView(
            id,
            request.ownerType(),
            request.ownerId(),
            request.purpose(),
            request.originalFilename(),
            request.declaredContentType(),
            request.sizeBytes(),
            clock.instant());
    stored.put(id, view);
    return Result.success(view);
  }

  @Override
  public Optional<StoredDocumentView> find(DocumentId id) {
    return Optional.ofNullable(stored.get(id));
  }

  @Override
  public Result<SignedUrlView> signedUrl(DocumentId id, Duration ttl) {
    synchronized (this) {
      signedTtls.add(ttl);
    }
    if (signedUrlFailure != null) {
      return Result.failure(signedUrlFailure);
    }
    return Result.success(
        new SignedUrlView(URI.create(SIGNED_BASE + id.value()), clock.instant().plus(ttl)));
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    return Result.success(URI.create(PUBLIC_BASE + id.value()));
  }

  @Override
  public synchronized Result<Void> delete(DocumentId id) {
    deleted.add(id);
    stored.remove(id);
    return Result.success();
  }

  @Override
  public UploadPolicyView uploadPolicy(DocumentPurpose purpose) {
    if (policyException != null) {
      throw policyException;
    }
    return switch (purpose) {
      case COMPANY_LOGO ->
          new UploadPolicyView(
              purpose,
              List.of("image/png", "image/jpeg"),
              List.of("png", "jpg", "jpeg"),
              2 * MB,
              1,
              true);
      case COMPANY_IMAGE ->
          new UploadPolicyView(
              purpose,
              List.of("image/png", "image/jpeg"),
              List.of("png", "jpg", "jpeg"),
              2 * MB,
              10,
              true);
      case COMPANY_DOCUMENT ->
          new UploadPolicyView(
              purpose,
              List.of("application/pdf", "image/jpeg", "image/png"),
              List.of("pdf", "jpg", "jpeg", "png"),
              5 * MB,
              null,
              false);
      default -> throw new IllegalArgumentException("not a company purpose: " + purpose);
    };
  }

  public synchronized void reset() {
    requests.clear();
    deleted.clear();
    signedTtls.clear();
    storeFailure = null;
    signedUrlFailure = null;
    policyException = null;
  }

  public void failStore(Error e) {
    storeFailure = e;
  }

  public void failSignedUrl(Error e) {
    signedUrlFailure = e;
  }

  public void throwOnPolicy(RuntimeException e) {
    policyException = e;
  }

  public synchronized List<StoreDocumentRequest> requests() {
    return List.copyOf(requests);
  }

  public synchronized List<DocumentId> deleted() {
    return List.copyOf(deleted);
  }

  public synchronized List<Duration> signedTtls() {
    return List.copyOf(signedTtls);
  }
}
