package org.jobsite.documentlanguage.application.query;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.port.SignedUrlIssuer;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * ReadSignedContent (plan S4): {@code SIGNED_URL_INVALID} / {@code SIGNED_URL_EXPIRED} from the
 * issuer, then {@code NOT_FOUND} for unknown or deleted documents (INV-BC03-04).
 */
public final class ReadSignedContentHandler
    implements QueryHandler<ReadSignedContent, StreamedContent> {

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;
  private final SignedUrlIssuer signedUrlIssuer;
  private final Clock clock;

  public ReadSignedContentHandler(
      StoredDocumentRepository documents,
      BlobStorage blobStorage,
      SignedUrlIssuer signedUrlIssuer,
      Clock clock) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
    this.signedUrlIssuer = Objects.requireNonNull(signedUrlIssuer, "signedUrlIssuer");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<ReadSignedContent> queryType() {
    return ReadSignedContent.class;
  }

  @Override
  public Result<StreamedContent> handle(ReadSignedContent query) {
    return signedUrlIssuer
        .verify(query.token(), clock.instant())
        .flatMap(id ->
            documents
                .findById(id)
                .map(StoredDocument::ensureReadable)
                .orElseGet(() -> Result.failure(DocumentLanguageErrors.notFound())))
        .flatMap(d -> ReadPublicContentHandler.content(blobStorage, d));
  }
}
