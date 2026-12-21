package org.jobsite.employer.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Removes an image; #21c {@code ["images"]}; the file is deleted after the save. */
public final class RemoveCompanyImageHandler
    implements CommandHandler<RemoveCompanyImageCommand, Void> {

  private final MediaHandlers media;

  public RemoveCompanyImageHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<RemoveCompanyImageCommand> commandType() {
    return RemoveCompanyImageCommand.class;
  }

  @Override
  public Result<Void> handle(RemoveCompanyImageCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer e = loaded.value();
    return e.removeImage(c.documentId(), media.clock().instant())
        .flatMap(v -> media.saveThenDelete(e, c.documentId()));
  }
}
