package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;

/** Metadata of a company document stored in BC-03. */
public record CompanyDocument(
    DocumentId documentId, CompanyDocumentType type, String displayName, Instant uploadedAt)
    implements ValueObject {

  public CompanyDocument {
    Objects.requireNonNull(documentId, "documentId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(displayName, "displayName");
    Objects.requireNonNull(uploadedAt, "uploadedAt");
  }
}
