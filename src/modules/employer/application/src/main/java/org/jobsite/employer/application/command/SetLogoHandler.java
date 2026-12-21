package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.port.DocumentStore;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Uploads or replaces the logo; #21c {@code ["logo"]}; the old logo is deleted last. */
public final class SetLogoHandler implements CommandHandler<SetLogoCommand, DocumentId> {

  private final MediaHandlers media;

  public SetLogoHandler(
      EmployerRepository employers, DocumentStore documents, EventPublisher events, Clock clock) {
    this.media = new MediaHandlers(employers, documents, events, clock);
  }

  @Override
  public Class<SetLogoCommand> commandType() {
    return SetLogoCommand.class;
  }

  @Override
  public Result<DocumentId> handle(SetLogoCommand c) {
    Result<Employer> loaded = Employers.loadAsOwner(media.employers(), c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    AtomicReference<Optional<DocumentId>> old = new AtomicReference<>(Optional.empty());
    Result<DocumentId> r =
        media.upload(
            loaded.value(),
            CompanyFilePurpose.LOGO,
            c.fileName(),
            c.contentType(),
            c.size(),
            c.content(),
            (e, id) -> {
              old.set(e.setLogo(id, media.clock().instant()));
              return Result.success();
            });
    r.onSuccess(id -> old.get().ifPresent(o -> media.delete(c.id(), o)));
    return r;
  }
}
