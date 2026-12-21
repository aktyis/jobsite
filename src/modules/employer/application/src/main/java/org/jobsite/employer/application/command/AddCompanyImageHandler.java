package org.jobsite.employer.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Adds an image (at most 10, checked before storing); #21c {@code ["images"]}. */
public final class AddCompanyImageHandler
    implements CommandHandler<AddCompanyImageCommand, DocumentId> {

  private final MediaHandlers media;

  public AddCompanyImageHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<AddCompanyImageCommand> commandType() {
    return AddCompanyImageCommand.class;
  }

  @Override
  public Result<DocumentId> handle(AddCompanyImageCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    if (loaded.value().images().size() >= Employer.MAX_IMAGES) {
      return Result.failure(EmployerErrors.imageLimit());
    }
    return media.upload(
        loaded.value(),
        CompanyFilePurpose.IMAGE,
        c.fileName(),
        c.contentType(),
        c.size(),
        c.content(),
        (e, id) -> e.addImage(id, media.clock().instant()));
  }
}
