package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.port.DocumentStore;

/** Handles {@link DeleteSupplementaryDocumentCommand}. */
public final class DeleteSupplementaryDocumentHandler
    implements CommandHandler<DeleteSupplementaryDocumentCommand, Void> {

  private final Seekers seekers;
  private final DocumentStore documents;

  public DeleteSupplementaryDocumentHandler(Seekers seekers, DocumentStore documents) {
    this.seekers = seekers;
    this.documents = documents;
  }

  @Override
  public Class<DeleteSupplementaryDocumentCommand> commandType() {
    return DeleteSupplementaryDocumentCommand.class;
  }

  @Override
  public Result<Void> handle(DeleteSupplementaryDocumentCommand c) {
    return seekers.change(
        c.jobSeekerId(),
        s -> {
          Result<Void> state = s.checkEditable();
          if (state.isFailure()) {
            return state;
          }
          if (s.findDocument(c.documentId()).isEmpty()) {
            return Result.failure(JobSeekerProfileErrors.documentNotFound());
          }
          Result<Void> deleted = documents.delete(c.documentId());
          return deleted.isFailure() ? deleted : s.removeSupplementaryDocument(c.documentId());
        });
  }
}
