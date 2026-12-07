package org.jobsite.documentlanguage.application.query;

import java.net.URI;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.PublicAccessPolicy;
import org.jobsite.documentlanguage.domain.port.PublicUrlBuilder;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/** GetPublicUrl (plan S5; INV-BC03-10): NOT_FOUND if unknown/deleted, NOT_PUBLIC if private. */
public final class GetPublicUrlHandler implements QueryHandler<GetPublicUrl, URI> {

  private final StoredDocumentRepository documents;
  private final PublicUrlBuilder publicUrlBuilder;

  public GetPublicUrlHandler(
      StoredDocumentRepository documents, PublicUrlBuilder publicUrlBuilder) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.publicUrlBuilder = Objects.requireNonNull(publicUrlBuilder, "publicUrlBuilder");
  }

  @Override
  public Class<GetPublicUrl> queryType() {
    return GetPublicUrl.class;
  }

  @Override
  public Result<URI> handle(GetPublicUrl query) {
    return documents
        .findById(query.documentId())
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .ensure(
            d -> PublicAccessPolicy.mayBePublic(d.purpose()), DocumentLanguageErrors.notPublic())
        .map(d -> publicUrlBuilder.build(d.id()));
  }
}
