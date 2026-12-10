package org.jobsite.jobseekerprofile.acceptance.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.model.SignedUrl;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/**
 * Fake of the BC-04 {@link DocumentStore} port (package §9.2). Upload rules are the BC-03 values
 * (G-XQ-21) and can be replaced per purpose to prove that BC-04 has no local constants
 * (T-BC04-A27). {@code store} records each call (purpose, owner, name, bytes read) and returns
 * sequential document ids; it can be made UNAVAILABLE. Signed URLs are {@code
 * https://files.test/<documentId>?ttl=<seconds>} expiring at now + ttl.
 */
public final class FakeDocumentStore implements DocumentStore {

  public static final String PDF = "application/pdf";
  public static final String DOCX =
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
  public static final String TXT = "text/plain";
  public static final String PNG = "image/png";
  public static final String JPEG = "image/jpeg";
  public static final long FIVE_MB = 5L * 1024 * 1024;

  public static final UploadRules CV_RULES = new UploadRules(List.of(PDF, DOCX, TXT), FIVE_MB);
  public static final UploadRules SUPPLEMENTARY_RULES =
      new UploadRules(List.of(PDF, JPEG, PNG), FIVE_MB);

  /** One {@code store} call. */
  public record Stored(
      DocumentId documentId,
      JobSeekerId owner,
      SeekerDocumentPurpose purpose,
      String fileName,
      String contentType,
      long sizeBytes,
      int bytesRead) {}

  private final Clock clock;
  private final Map<SeekerDocumentPurpose, UploadRules> rules = new LinkedHashMap<>();
  private final List<Stored> stored = new ArrayList<>();
  private final List<DocumentId> deleted = new ArrayList<>();
  private final List<DocumentId> signed = new ArrayList<>();
  private boolean unavailable;
  private long sequence = 0xD0C0_0000L;

  public FakeDocumentStore(Clock clock) {
    this.clock = Objects.requireNonNull(clock, "clock");
    rules.put(SeekerDocumentPurpose.CV, CV_RULES);
    rules.put(SeekerDocumentPurpose.SUPPLEMENTARY, SUPPLEMENTARY_RULES);
  }

  public synchronized void setRules(SeekerDocumentPurpose purpose, UploadRules value) {
    rules.put(purpose, value);
  }

  public synchronized void setUnavailable(boolean value) {
    this.unavailable = value;
  }

  private static Error unavailableError() {
    return Error.unavailable(Codes.DOCUMENT_STORE_UNAVAILABLE, "document store down (fake)");
  }

  @Override
  public synchronized Result<DocumentId> store(
      JobSeekerId owner,
      SeekerDocumentPurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes) {
    if (unavailable) {
      return Result.failure(unavailableError());
    }
    int read;
    try (content) {
      read = content.readAllBytes().length;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    DocumentId id =
        new DocumentId(new UUID(0x0000_0000_0000_4000L, 0x8000_0000_0000_0000L | sequence++));
    stored.add(new Stored(id, owner, purpose, fileName, contentType, sizeBytes, read));
    return Result.success(id);
  }

  @Override
  public synchronized Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
    if (unavailable) {
      return Result.failure(unavailableError());
    }
    signed.add(id);
    return Result.success(
        new SignedUrl(
            URI.create("https://files.test/" + id.value() + "?ttl=" + ttl.toSeconds()),
            clock.instant().plus(ttl)));
  }

  @Override
  public synchronized Result<Void> delete(DocumentId id) {
    if (unavailable) {
      return Result.failure(unavailableError());
    }
    deleted.add(id);
    return Result.success();
  }

  @Override
  public synchronized UploadRules uploadRules(SeekerDocumentPurpose purpose) {
    return rules.get(purpose);
  }

  public synchronized List<Stored> stored() {
    return List.copyOf(stored);
  }

  public synchronized List<DocumentId> deleted() {
    return List.copyOf(deleted);
  }

  public synchronized List<DocumentId> signed() {
    return List.copyOf(signed);
  }
}
