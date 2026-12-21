package org.jobsite.jobseekerprofile.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.model.SupplementaryDocument;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/** Handles {@link AddSupplementaryDocumentCommand}. */
public final class AddSupplementaryDocumentHandler
    implements CommandHandler<AddSupplementaryDocumentCommand, DocumentId> {

  private final Seekers seekers;
  private final DocumentStore documents;
  private final Clock clock;

  public AddSupplementaryDocumentHandler(Seekers seekers, DocumentStore documents, Clock clock) {
    this.seekers = seekers;
    this.documents = documents;
    this.clock = clock;
  }

  @Override
  public Class<AddSupplementaryDocumentCommand> commandType() {
    return AddSupplementaryDocumentCommand.class;
  }

  @Override
  public Result<DocumentId> handle(AddSupplementaryDocumentCommand c) {
    return seekers.change(
        c.jobSeekerId(),
        s -> {
          Result<Void> state = s.checkCanUpload();
          if (state.isFailure()) {
            return Result.failure(state.error());
          }
          if (c.displayName() == null
              || c.displayName().isBlank()
              || c.displayName().strip().length() > 200) {
            return Result.failure(JobSeekerProfileErrors.fieldInvalid());
          }
          UploadRules rules = documents.uploadRules(SeekerDocumentPurpose.SUPPLEMENTARY);
          if (!rules.allows(c.contentType())) {
            return Result.failure(JobSeekerProfileErrors.unsupportedFileType());
          }
          if (!rules.fits(c.sizeBytes())) {
            return Result.failure(JobSeekerProfileErrors.fileTooLarge());
          }
          String name = c.displayName().strip();
          Result<DocumentId> stored =
              documents.store(
                  c.jobSeekerId(),
                  SeekerDocumentPurpose.SUPPLEMENTARY,
                  name,
                  c.contentType(),
                  c.content(),
                  c.sizeBytes());
          if (stored.isFailure()) {
            return Result.failure(stored.error());
          }
          Result<Void> added =
              s.addSupplementaryDocument(
                  new SupplementaryDocument(stored.value(), name, clock.instant()));
          return added.isFailure() ? Result.failure(added.error()) : Result.success(stored.value());
        });
  }
}
