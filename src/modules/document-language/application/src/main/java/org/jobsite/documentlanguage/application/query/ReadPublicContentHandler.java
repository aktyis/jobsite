package org.jobsite.documentlanguage.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.command.BlobCalls;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.policy.PublicAccessPolicy;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * ReadPublicContent (plan S5; INV-BC03-05): NOT_FOUND for unknown, deleted and private documents
 * alike, so the endpoint reveals nothing about private files.
 */
public final class ReadPublicContentHandler
    implements QueryHandler<ReadPublicContent, StreamedContent> {

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;

  public ReadPublicContentHandler(StoredDocumentRepository documents, BlobStorage blobStorage) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
  }

  @Override
  public Class<ReadPublicContent> queryType() {
    return ReadPublicContent.class;
  }

  @Override
  public Result<StreamedContent> handle(ReadPublicContent query) {
    return documents
        .findById(query.documentId())
        .filter(d -> PublicAccessPolicy.mayBePublic(d.purpose()))
        .map(StoredDocument::ensureReadable)
        .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound()))
        .flatMap(d -> content(blobStorage, d));
  }

  static Result<StreamedContent> content(BlobStorage blobStorage, StoredDocument d) {
    return BlobCalls.get(blobStorage, d.storageKey())
        .map(in -> new StreamedContent(d.contentType(), d.sizeBytes(), d.sha256(), in));
  }
}
