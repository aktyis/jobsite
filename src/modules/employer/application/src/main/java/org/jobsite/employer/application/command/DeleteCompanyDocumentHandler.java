package org.jobsite.employer.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Deletes a company document (OWNER only); the file is deleted after the save. */
public final class DeleteCompanyDocumentHandler
    implements CommandHandler<DeleteCompanyDocumentCommand, Void> {

  private final MediaHandlers media;

  public DeleteCompanyDocumentHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<DeleteCompanyDocumentCommand> commandType() {
    return DeleteCompanyDocumentCommand.class;
  }

  @Override
  public Result<Void> handle(DeleteCompanyDocumentCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    return e.removeDocument(c.documentId()).flatMap(v -> media.saveThenDelete(e, c.documentId()));
  }
}
