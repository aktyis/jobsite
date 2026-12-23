package org.jobsite.documentlanguage.application.command;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.jobsite.documentlanguage.domain.model.OwnerRef;
import org.jobsite.documentlanguage.domain.model.OwnerType;
import org.jobsite.documentlanguage.domain.model.StoredDocument;
import org.jobsite.documentlanguage.domain.port.BlobStorage;
import org.jobsite.documentlanguage.domain.repository.StoredDocumentRepository;

/**
 * PurgeSeekerDocuments (package §14.1 steps 3–5; INV-BC03-07). Called directly by the #8 subscriber
 * in its inbox transaction (K-47 forbids an own-module send). All documents of the seeker are
 * loaded, soft-deleted ones included (P3-BC03-B2: their file names are personal data too). The
 * blobs of undeleted documents are removed first (a delete is idempotent, so a retry after a
 * partial run is safe; earlier deletes already removed the others); only then is every document
 * that is undeleted or still has a file name marked purged and saved together (Foundations §6.2
 * named exception, bound: one seeker). Any blob failure returns {@code STORAGE_UNAVAILABLE} (kind
 * UNAVAILABLE) so the inbox retries. The result is the number of rows changed.
 */
public final class PurgeSeekerDocumentsHandler
    implements CommandHandler<PurgeSeekerDocumentsCommand, Integer> {

  private static final Logger LOG = System.getLogger(PurgeSeekerDocumentsHandler.class.getName());

  private final StoredDocumentRepository documents;
  private final BlobStorage blobStorage;
  private final Clock clock;

  public PurgeSeekerDocumentsHandler(
      StoredDocumentRepository documents, BlobStorage blobStorage, Clock clock) {
    this.documents = Objects.requireNonNull(documents, "documents");
    this.blobStorage = Objects.requireNonNull(blobStorage, "blobStorage");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<PurgeSeekerDocumentsCommand> commandType() {
    return PurgeSeekerDocumentsCommand.class;
  }

  @Override
  public Result<Integer> handle(PurgeSeekerDocumentsCommand command) {
    OwnerRef owner = new OwnerRef(OwnerType.JOB_SEEKER, command.jobSeekerId().value());
    List<StoredDocument> owned = documents.findAllByOwner(owner);
    for (StoredDocument document : owned) {
      if (document.isDeleted()) {
        continue;
      }
      if (BlobCalls.delete(blobStorage, document.storageKey()).isFailure()) {
        LOG.log(
            Level.WARNING,
            "purge of seeker {0}: blob delete failed for document {1}; will retry",
            command.jobSeekerId().value(),
            document.id());
        return Result.failure(DocumentLanguageErrors.storageUnavailable());
      }
    }
    Instant now = clock.instant();
    List<StoredDocument> changed =
        owned.stream().filter(d -> !d.isDeleted() || d.originalFilename() != null).toList();
    changed.forEach(d -> d.markPurged(now));
    documents.saveAll(changed);
    LOG.log(
        Level.INFO,
        "purged {0} documents of seeker {1}",
        changed.size(),
        command.jobSeekerId().value());
    return Result.success(changed.size());
  }
}
