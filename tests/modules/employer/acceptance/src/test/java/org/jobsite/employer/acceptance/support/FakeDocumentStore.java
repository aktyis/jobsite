package org.jobsite.employer.acceptance.support;

import java.io.InputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.domain.port.DocumentStore;

/**
 * Double of the BC-05 {@code DocumentStore} port (package §9.2). Records stores (with purpose and
 * owner), deletes and signed URL requests. The upload rules default to the BC-03 values (G-XQ-21)
 * and can be replaced per purpose, so a test can prove there are no local constants.
 */
public final class FakeDocumentStore implements DocumentStore {

  public static final long MB = 1024L * 1024L;
  public static final String PUBLIC_BASE = "https://public.docs.test/";
  public static final String SIGNED_BASE = "https://signed.docs.test/";

  /** One stored file. */
  public record Stored(
      DocumentId id,
      EmployerId owner,
      CompanyFilePurpose purpose,
      String fileName,
      String contentType,
      long sizeBytes) {}

  /** One signed URL request. */
  public record SignedUrlRequest(DocumentId id, Duration ttl) {}

  private final Clock clock;
  private final AtomicLong next = new AtomicLong(0xD0001L);
  private final List<Stored> stored = new ArrayList<>();
  private final List<DocumentId> deleted = new ArrayList<>();
  private final List<SignedUrlRequest> signedUrls = new ArrayList<>();
  private final Map<CompanyFilePurpose, UploadRules> rules =
      new EnumMap<>(CompanyFilePurpose.class);
  private Error nextStoreFailure;
  private Error signedUrlFailure;

  public FakeDocumentStore(Clock clock) {
    this.clock = clock;
    rules.put(CompanyFilePurpose.LOGO, new UploadRules(List.of("image/png", "image/jpeg"), 2 * MB));
    rules.put(
        CompanyFilePurpose.IMAGE, new UploadRules(List.of("image/png", "image/jpeg"), 2 * MB));
    rules.put(
        CompanyFilePurpose.DOCUMENT,
        new UploadRules(List.of("application/pdf", "image/jpeg", "image/png"), 5 * MB));
  }

  @Override
  public synchronized Result<DocumentId> store(
      EmployerId owner,
      CompanyFilePurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes) {
    if (nextStoreFailure != null) {
      Error e = nextStoreFailure;
      nextStoreFailure = null;
      return Result.failure(e);
    }
    DocumentId id =
        new DocumentId(
            new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | next.getAndIncrement()));
    stored.add(new Stored(id, owner, purpose, fileName, contentType, sizeBytes));
    return Result.success(id);
  }

  @Override
  public synchronized Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
    signedUrls.add(new SignedUrlRequest(id, ttl));
    if (signedUrlFailure != null) {
      return Result.failure(signedUrlFailure);
    }
    return Result.success(new SignedUrl(signedUrlOf(id, ttl), clock.instant().plus(ttl)));
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    return Result.success(publicUrlOf(id));
  }

  @Override
  public synchronized Result<Void> delete(DocumentId id) {
    deleted.add(id);
    return Result.success();
  }

  @Override
  public synchronized UploadRules uploadRules(CompanyFilePurpose purpose) {
    return rules.get(purpose);
  }

  public static URI publicUrlOf(DocumentId id) {
    return URI.create(PUBLIC_BASE + id.value());
  }

  public static URI signedUrlOf(DocumentId id, Duration ttl) {
    return URI.create(SIGNED_BASE + id.value() + "?ttl=" + ttl.toSeconds());
  }

  public synchronized void rules(CompanyFilePurpose purpose, UploadRules value) {
    rules.put(purpose, value);
  }

  public synchronized void failNextStore(Error error) {
    this.nextStoreFailure = error;
  }

  public synchronized void failSignedUrls(Error error) {
    this.signedUrlFailure = error;
  }

  public synchronized List<Stored> stored() {
    return List.copyOf(stored);
  }

  public synchronized List<DocumentId> deleted() {
    return List.copyOf(deleted);
  }

  public synchronized List<SignedUrlRequest> signedUrlRequests() {
    return List.copyOf(signedUrls);
  }

  /** Stored and not deleted documents of one purpose. */
  public synchronized List<DocumentId> live(CompanyFilePurpose purpose) {
    return stored.stream()
        .filter(s -> s.purpose() == purpose)
        .map(Stored::id)
        .filter(id -> !deleted.contains(id))
        .toList();
  }
}
