package org.jobsite.documentlanguage.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.DocumentLanguageMapping;
import org.jobsite.documentlanguage.contracts.api.StoredDocumentView;

/** GetDocumentMetadata (plan S2). */
public final class GetDocumentMetadataHandler
    implements QueryHandler<GetDocumentMetadata, Optional<StoredDocumentView>> {

  private final DocumentLanguageDependencies deps;

  public GetDocumentMetadataHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<GetDocumentMetadata> queryType() {
    return GetDocumentMetadata.class;
  }

  @Override
  public Result<Optional<StoredDocumentView>> handle(GetDocumentMetadata query) {
    return Result.success(
        deps.documents()
            .findById(query.documentId())
            .filter(d -> !d.isDeleted())
            .map(DocumentLanguageMapping::view));
  }
}
