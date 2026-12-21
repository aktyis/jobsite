package org.jobsite.jobseekerprofile.infrastructure.adapter;

import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.model.SignedUrl;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/** {@link DocumentStore} over BC-03 (package §9.2, G-XQ-21). */
public final class DocumentStoreAdapter implements DocumentStore {

  private final org.jobsite.documentlanguage.contracts.api.DocumentStore store;

  public DocumentStoreAdapter(org.jobsite.documentlanguage.contracts.api.DocumentStore store) {
    this.store = store;
  }

  static DocumentPurpose purpose(SeekerDocumentPurpose p) {
    return switch (p) {
      case CV -> DocumentPurpose.CV;
      case SUPPLEMENTARY -> DocumentPurpose.SUPPLEMENTARY_DOCUMENT;
    };
  }

  /** BC-03 errors in BC-04 codes. */
  static Error map(Error e) {
    String code = e.code().toUpperCase(Locale.ROOT);
    if (e.kind() == ErrorKind.UNAVAILABLE) {
      return JobSeekerProfileErrors.documentStoreUnavailable();
    }
    if (code.contains("TYPE")) {
      return JobSeekerProfileErrors.unsupportedFileType();
    }
    if (code.contains("SIZE") || code.contains("LARGE")) {
      return JobSeekerProfileErrors.fileTooLarge();
    }
    if (e.kind() == ErrorKind.NOT_FOUND) {
      return JobSeekerProfileErrors.documentNotFound();
    }
    return e;
  }

  @Override
  public Result<DocumentId> store(
      JobSeekerId owner,
      SeekerDocumentPurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes) {
    Result<StoredDocumentView> r;
    try {
      r =
          store.store(
              new StoreDocumentRequest(
                  OwnerType.JOB_SEEKER,
                  owner.value(),
                  purpose(purpose),
                  fileName,
                  contentType,
                  sizeBytes,
                  content));
    } catch (RuntimeException e) {
      return Result.failure(JobSeekerProfileErrors.documentStoreUnavailable());
    }
    return r.isSuccess() ? Result.success(r.value().documentId()) : Result.failure(map(r.error()));
  }

  @Override
  public Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
    try {
      var r = store.signedUrl(id, ttl);
      return r.isSuccess()
          ? Result.success(new SignedUrl(r.value().url(), r.value().expiresAt()))
          : Result.failure(map(r.error()));
    } catch (RuntimeException e) {
      return Result.failure(JobSeekerProfileErrors.documentStoreUnavailable());
    }
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    try {
      Result<Void> r = store.delete(id);
      if (r.isFailure() && r.error().kind() == ErrorKind.NOT_FOUND) {
        return Result.success();
      }
      return r.isSuccess() ? r : Result.failure(map(r.error()));
    } catch (RuntimeException e) {
      return Result.failure(JobSeekerProfileErrors.documentStoreUnavailable());
    }
  }

  @Override
  public UploadRules uploadRules(SeekerDocumentPurpose purpose) {
    UploadPolicyView p = store.uploadPolicy(purpose(purpose));
    return new UploadRules(p.allowedContentTypes(), p.maxSizeBytes());
  }
}
