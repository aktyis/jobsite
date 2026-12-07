package org.jobsite.documentlanguage.application.query;

import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.application.command.BlobCalls;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.PublicAccessPolicy;

/**
 * ReadPublicContent (plan S5; INV-BC03-05): NOT_FOUND for unknown, deleted and private documents
 * alike, so the endpoint reveals nothing about private files.
 */
public final class ReadPublicContentHandler
    implements QueryHandler<ReadPublicContent, StreamedContent> {

  private final DocumentLanguageDependencies deps;

  public ReadPublicContentHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<ReadPublicContent> queryType() {
    return ReadPublicContent.class;
  }

  @Override
  public Result<StreamedContent> handle(ReadPublicContent query) {
    return deps.documents()
        .findById(query.documentId())
        .filter(d -> PublicAccessPolicy.mayBePublic(d.purpose()))
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .flatMap(d -> content(deps, d));
  }

  static Result<StreamedContent> content(DocumentLanguageDependencies deps, StoredDocument d) {
    return BlobCalls.get(deps.blobStorage(), d.storageKey())
        .map(in -> new StreamedContent(d.contentType(), d.sizeBytes(), d.sha256(), in));
  }
}
