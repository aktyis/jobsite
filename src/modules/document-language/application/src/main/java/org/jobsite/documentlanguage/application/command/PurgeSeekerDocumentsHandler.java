package org.jobsite.documentlanguage.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.application.DocumentLanguageDependencies;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.jobsite.documentlanguage.domain.model.StoredDocument;

/**
 * PurgeSeekerDocuments (package §14.1 steps 3–5; INV-BC03-07). Called directly by the #8 subscriber
 * in its inbox transaction (K-47 forbids an own-module send). Every blob is removed first (a delete
 * is idempotent, so a retry after a partial run is safe); only then are all documents marked purged
 * and saved together (Foundations §6.2 named exception, bound: one seeker). Any blob failure
 * returns {@code STORAGE_UNAVAILABLE} (kind UNAVAILABLE) so the inbox retries.
 */
public final class PurgeSeekerDocumentsHandler
    implements CommandHandler<PurgeSeekerDocumentsCommand, Integer> {

  private static final Logger LOG = System.getLogger(PurgeSeekerDocumentsHandler.class.getName());

  private final DocumentLanguageDependencies deps;

  public PurgeSeekerDocumentsHandler(DocumentLanguageDependencies deps) {
    this.deps = deps;
  }

  @Override
  public Class<PurgeSeekerDocumentsCommand> commandType() {
    return PurgeSeekerDocumentsCommand.class;
  }

  @Override
  public Result<Integer> handle(PurgeSeekerDocumentsCommand command) {
    OwnerRef owner = new OwnerRef(OwnerType.JOB_SEEKER, command.jobSeekerId().value());
    List<StoredDocument> documents = deps.documents().findUndeletedByOwner(owner);
    for (StoredDocument document : documents) {
      if (BlobCalls.delete(deps.blobStorage(), document.storageKey()).isFailure()) {
        LOG.log(
            Level.WARNING,
            "purge of seeker {0}: blob delete failed for document {1}; will retry",
            command.jobSeekerId(),
            document.id());
        return Result.failure(DocumentLanguageErrors.storageUnavailable());
      }
    }
    Instant now = deps.clock().instant();
    documents.forEach(d -> d.markPurged(now));
    deps.documents().saveAll(documents);
    LOG.log(
        Level.INFO, "purged {0} documents of seeker {1}", documents.size(), command.jobSeekerId());
    return Result.success(documents.size());
  }
}
