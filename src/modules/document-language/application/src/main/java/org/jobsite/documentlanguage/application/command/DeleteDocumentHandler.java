package org.jobsite.documentlanguage.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * DeleteDocument (plan S4; INV-BC03-03): remove the blob first, then mark the row deleted. Unknown
 * or already deleted ids succeed; a blob failure leaves the row unchanged.
 */
public final class DeleteDocumentHandler implements CommandHandler<DeleteDocument, Void> {

  private static final Logger LOG = System.getLogger(DeleteDocumentHandler.class.getName());

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;
  private final Clock clock;

  public DeleteDocumentHandler(
      StoredDocumentRepository documents, BlobStorage blobStorage, Clock clock) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<DeleteDocument> commandType() {
    return DeleteDocument.class;
  }

  @Override
  public Result<Void> handle(DeleteDocument command) {
    Optional<StoredDocument> found = documents.findById(command.documentId());
    if (found.isEmpty() || found.get().isDeleted()) {
      return Result.success();
    }
    StoredDocument document = found.get();
    Result<Void> deleted = BlobCalls.delete(blobStorage, document.storageKey());
    if (deleted.isFailure()) {
      LOG.log(Level.WARNING, "blob delete failed for document {0}", document.id());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
    document.markDeleted(clock.instant());
    documents.save(document);
    return Result.success();
  }
}
