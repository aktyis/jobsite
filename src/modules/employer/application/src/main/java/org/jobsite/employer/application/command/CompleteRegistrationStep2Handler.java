package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.FieldLimits;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Step 2 by an OWNER of the employer, also while {@code PENDING_ACTIVATION} (INV-11, P15). */
public final class CompleteRegistrationStep2Handler
    implements CommandHandler<CompleteRegistrationStep2Command, Void> {

  private final EmployerRepository employers;
  private final TaxonomyReader taxonomy;
  private final EventPublisher events;
  private final Clock clock;

  public CompleteRegistrationStep2Handler(
      EmployerRepository employers, TaxonomyReader taxonomy, EventPublisher events, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<CompleteRegistrationStep2Command> commandType() {
    return CompleteRegistrationStep2Command.class;
  }

  @Override
  public Result<Void> handle(CompleteRegistrationStep2Command c) {
    Result<Void> lengths =
        FieldLimits.checkProfile(
            null, c.description(), c.industryCode(), c.companySizeCode(), c.address(), c.website());
    if (lengths.isFailure()) {
      return lengths;
    }
    Result<Employer> loaded = Employers.loadAsOwner(employers, c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    Result<Void> valid =
        Employers.checkWebsite(c.website())
            .flatMap(v -> Employers.checkCodes(taxonomy, c.industryCode(), c.companySizeCode()));
    if (valid.isFailure()) {
      return valid;
    }
    Employer e = loaded.value();
    e.completeStep2(
        c.website(),
        c.industryCode(),
        c.companySizeCode(),
        c.address(),
        c.description(),
        clock.instant());
    return employers.save(e).onSuccess(v -> DomainEvents.publish(events, e));
  }
}
