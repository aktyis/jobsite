package org.jobsite.documentlanguage.application.query;

import java.net.URI;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.PublicAccessPolicy;

/** GetPublicUrl (plan S5; INV-BC03-10): NOT_FOUND if unknown/deleted, NOT_PUBLIC if private. */
public final class GetPublicUrlHandler implements QueryHandler<GetPublicUrl, URI> {

  private final DocumentLanguageDependencies deps;

  public GetPublicUrlHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<GetPublicUrl> queryType() {
    return GetPublicUrl.class;
  }

  @Override
  public Result<URI> handle(GetPublicUrl query) {
    return deps.documents()
        .findById(query.documentId())
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .ensure(
            d -> PublicAccessPolicy.mayBePublic(d.purpose()), DocumentLanguageErrors.notPublic())
        .map(d -> deps.publicUrlBuilder().build(d.id()));
  }
}
