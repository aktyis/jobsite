package org.jobsite.employer.application.command;

import java.time.Clock;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.employer.domain.model.CompanyDocument;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.FieldLimits;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Uploads a company document (OWNER only, INV-04); no event. */
public final class UploadCompanyDocumentHandler
    implements CommandHandler<UploadCompanyDocumentCommand, DocumentId> {

  private final MediaHandlers media;

  public UploadCompanyDocumentHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<UploadCompanyDocumentCommand> commandType() {
    return UploadCompanyDocumentCommand.class;
  }

  @Override
  public Result<DocumentId> handle(UploadCompanyDocumentCommand c) {
    Result<Void> length =
        FieldLimits.check("displayName", c.displayName(), FieldLimits.DISPLAY_NAME);
    if (length.isFailure()) {
      return Result.failure(length.error());
    }
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    if (c.type() == null || c.displayName() == null || c.displayName().isBlank()) {
      return Result.failure(EmployerErrors.fieldInvalid("displayName"));
    }
    String name = c.displayName().trim();
    return media.upload(
        loaded.value(),
        CompanyFilePurpose.DOCUMENT,
        name,
        c.contentType(),
        c.size(),
        c.content(),
        (e, id) -> {
          e.addDocument(new CompanyDocument(id, c.type(), name, media.clock().instant()));
          return Result.success();
        });
  }
}
