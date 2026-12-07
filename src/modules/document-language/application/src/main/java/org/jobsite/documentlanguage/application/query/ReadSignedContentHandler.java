package org.jobsite.documentlanguage.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;

/**
 * ReadSignedContent (plan S4): {@code SIGNED_URL_INVALID} / {@code SIGNED_URL_EXPIRED} from the
 * issuer, then {@code NOT_FOUND} for unknown or deleted documents (INV-BC03-04).
 */
public final class ReadSignedContentHandler
    implements QueryHandler<ReadSignedContent, StreamedContent> {

  private final DocumentLanguageDependencies deps;

  public ReadSignedContentHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<ReadSignedContent> queryType() {
    return ReadSignedContent.class;
  }

  @Override
  public Result<StreamedContent> handle(ReadSignedContent query) {
    return deps.signedUrlIssuer()
        .verify(query.token(), deps.clock().instant())
        .flatMap(id ->
            deps.documents()
                .findById(id)
                .map(StoredDocument::ensureReadable)
                .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound())))
        .flatMap(d -> ReadPublicContentHandler.content(deps, d));
  }
}
