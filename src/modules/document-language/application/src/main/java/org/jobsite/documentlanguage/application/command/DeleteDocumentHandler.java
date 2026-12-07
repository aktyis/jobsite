package org.jobsite.documentlanguage.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.StoredDocument;

/**
 * DeleteDocument (plan S4; INV-BC03-03): remove the blob first, then mark the row deleted. Unknown
 * or already deleted ids succeed; a blob failure leaves the row unchanged.
 */
public final class DeleteDocumentHandler implements CommandHandler<DeleteDocument, Void> {

  private static final Logger LOG = System.getLogger(DeleteDocumentHandler.class.getName());

  private final DocumentLanguageDependencies deps;

  public DeleteDocumentHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<DeleteDocument> commandType() {
    return DeleteDocument.class;
  }

  @Override
  public Result<Void> handle(DeleteDocument command) {
    Optional<StoredDocument> found = deps.documents().findById(command.documentId());
    if (found.isEmpty() || found.get().isDeleted()) {
      return Result.success();
    }
    StoredDocument document = found.get();
    Result<Void> deleted = BlobCalls.delete(deps.blobStorage(), document.storageKey());
    if (deleted.isFailure()) {
      LOG.log(Level.WARNING, "blob delete failed for document {0}", document.id());
      return Result.failure(DocumentLanguageErrors.storageUnavailable());
    }
    document.markDeleted(deps.clock().instant());
    deps.documents().save(document);
    return Result.success();
  }
}
