package org.jobsite.documentlanguage.application.command;

import org.jobsite.documentlanguage.contracts.api.ExtractedTextView;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.contracts.api.TranslatedTextView;
import org.jobsite.documentlanguage.contracts.api.UploadPolicyView;
import org.jobsite.documentlanguage.domain.model.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.ExtractedText;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.model.TranslatedText;
import org.jobsite.documentlanguage.domain.model.UploadPolicy;
import org.jobsite.documentlanguage.domain.policy.PublicAccessPolicy;

/** Maps the domain's own enums and values to the contract types (plan rule 2, R1). */
public final class DocumentLanguageMapping {

  private DocumentLanguageMapping() {}

  public static DocumentPurpose toDomain(
      org.jobsite.documentlanguage.contracts.api.DocumentPurpose purpose) {
    return DocumentPurpose.valueOf(purpose.name());
  }

  public static OwnerType toDomain(org.jobsite.documentlanguage.contracts.api.OwnerType type) {
    return OwnerType.valueOf(type.name());
  }

  public static org.jobsite.documentlanguage.contracts.api.DocumentPurpose toContract(
      DocumentPurpose purpose) {
    return org.jobsite.documentlanguage.contracts.api.DocumentPurpose.valueOf(purpose.name());
  }

  public static StoredDocumentView view(StoredDocument d) {
    return new StoredDocumentView(
        d.id(),
        org.jobsite.documentlanguage.contracts.api.OwnerType.valueOf(d.owner().type().name()),
        d.owner().ownerId(),
        toContract(d.purpose()),
        d.originalFilename(),
        d.contentType(),
        d.sizeBytes(),
        d.uploadedAt());
  }

  public static UploadPolicyView view(UploadPolicy p) {
    return new UploadPolicyView(
        toContract(p.purpose()),
        p.allowedContentTypes(),
        p.allowedExtensions(),
        p.maxSizeBytes(),
        p.maxFilesPerOwner(),
        PublicAccessPolicy.mayBePublic(p.purpose()));
  }

  public static ExtractedTextView view(
      org.jobsite.buildingblocks.sharedkernel.DocumentId id, ExtractedText t) {
    return new ExtractedTextView(
        id,
        t.text(),
        org.jobsite.documentlanguage.contracts.api.ExtractionMethod.valueOf(t.method().name()));
  }

  public static TranslatedTextView view(TranslatedText t) {
    return new TranslatedTextView(t.text(), t.textLanguage(), t.requestedTarget(), t.translated());
  }
}
