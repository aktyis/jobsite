package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.command.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/** GetDocumentMetadata (plan S2). */
public final class GetDocumentMetadataHandler
    implements QueryHandler<GetDocumentMetadata, Optional<StoredDocumentView>> {

  private final StoredDocumentRepository documents;

  public GetDocumentMetadataHandler(StoredDocumentRepository documents) {
    this.documents = Objects.requireNonNull(documents, "documents");
  }

  @Override
  public Class<GetDocumentMetadata> queryType() {
    return GetDocumentMetadata.class;
  }

  @Override
  public Result<Optional<StoredDocumentView>> handle(GetDocumentMetadata query) {
    return Result.success(
        documents
            .findById(query.documentId())
            .filter(d -> !d.isDeleted())
            .map(DocumentLanguageMapping::view));
  }
}
