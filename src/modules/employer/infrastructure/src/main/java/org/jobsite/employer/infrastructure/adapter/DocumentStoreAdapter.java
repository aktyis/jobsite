package org.jobsite.employer.infrastructure.adapter;

import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.documentlanguage.contracts.api.StoreDocumentRequest;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.SignedUrl;
import org.jobsite.employer.domain.policy.UploadRules;
import org.jobsite.employer.domain.port.DocumentStore;

/** {@link DocumentStore} over the BC-03 public API (package §9.2, XR-18, XR-33, XR-38). */
public final class DocumentStoreAdapter implements DocumentStore {

  private static final Map<String, Supplier<Error>> ERRORS =
      Map.of(
          "DOCUMENT_LANGUAGE_UNSUPPORTED_FORMAT", EmployerErrors::unsupportedFileType,
          "DOCUMENT_LANGUAGE_FILE_TOO_LARGE", EmployerErrors::fileTooLarge,
          "DOCUMENT_LANGUAGE_STORAGE_UNAVAILABLE", EmployerErrors::documentStoreUnavailable,
          "DOCUMENT_LANGUAGE_NOT_FOUND", EmployerErrors::documentNotFound);

  private final org.jobsite.documentlanguage.contracts.api.DocumentStore dls;

  public DocumentStoreAdapter(org.jobsite.documentlanguage.contracts.api.DocumentStore dls) {
    this.dls = Objects.requireNonNull(dls, "dls");
  }

  @Override
  public Result<DocumentId> store(
      EmployerId owner,
      CompanyFilePurpose purpose,
      String fileName,
      String contentType,
      InputStream content,
      long sizeBytes) {
    return mapped(
            dls.store(
                new StoreDocumentRequest(
                    OwnerType.EMPLOYER,
                    owner.value(),
                    purpose(purpose),
                    fileName,
                    contentType,
                    sizeBytes,
                    content)))
        .map(StoredDocumentView::documentId);
  }

  @Override
  public Result<SignedUrl> signedUrl(DocumentId id, Duration ttl) {
    return mapped(dls.signedUrl(id, ttl)).map(v -> new SignedUrl(v.url(), v.expiresAt()));
  }

  @Override
  public Result<URI> publicUrl(DocumentId id) {
    return mapped(dls.publicUrl(id));
  }

  @Override
  public Result<Void> delete(DocumentId id) {
    return mapped(dls.delete(id));
  }

  @Override
  public UploadRules uploadRules(CompanyFilePurpose purpose) {
    UploadPolicyView p = dls.uploadPolicy(purpose(purpose));
    return new UploadRules(p.allowedContentTypes(), p.maxSizeBytes());
  }

  static DocumentPurpose purpose(CompanyFilePurpose purpose) {
    return switch (purpose) {
      case LOGO -> DocumentPurpose.COMPANY_LOGO;
      case IMAGE -> DocumentPurpose.COMPANY_IMAGE;
      case DOCUMENT -> DocumentPurpose.COMPANY_DOCUMENT;
    };
  }

  private static <T> Result<T> mapped(Result<T> r) {
    if (r.isSuccess()) {
      return r;
    }
    return Result.failure(
        ERRORS.getOrDefault(r.error().code(), EmployerErrors::documentStoreUnavailable).get());
  }
}
