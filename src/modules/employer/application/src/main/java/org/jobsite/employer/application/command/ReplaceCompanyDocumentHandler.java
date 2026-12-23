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
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Replaces a company document (type and display name kept); the old file is deleted last. */
public final class ReplaceCompanyDocumentHandler
    implements CommandHandler<ReplaceCompanyDocumentCommand, DocumentId> {

  private final MediaHandlers media;

  public ReplaceCompanyDocumentHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<ReplaceCompanyDocumentCommand> commandType() {
    return ReplaceCompanyDocumentCommand.class;
  }

  @Override
  public Result<DocumentId> handle(ReplaceCompanyDocumentCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Employer employer = loaded.value();
    CompanyDocument old = employer.document(c.old()).orElse(null);
    if (old == null) {
      return Result.failure(EmployerErrors.documentNotFound());
    }
    Result<DocumentId> r =
        media.upload(
            employer,
            CompanyFilePurpose.DOCUMENT,
            c.fileName(),
            c.contentType(),
            c.size(),
            c.content(),
            (e, id) ->
                e.replaceDocument(
                    c.old(),
                    new CompanyDocument(
                        id, old.type(), old.displayName(), media.clock().instant())));
    r.onSuccess(id -> media.delete(c.id(), c.old()));
    return r;
  }
}
