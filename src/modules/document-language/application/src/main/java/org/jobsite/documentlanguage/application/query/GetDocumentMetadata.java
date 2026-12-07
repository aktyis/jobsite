package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;

/** Metadata of an undeleted document (package §10); empty if unknown or deleted. */
public record GetDocumentMetadata(DocumentId documentId)
    implements Query<Optional<StoredDocumentView>> {

  public GetDocumentMetadata {
    Objects.requireNonNull(documentId, "documentId");
  }
}
