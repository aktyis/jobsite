package org.jobsite.employer.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.domain.model.CompanyProfile;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerErrors;
import org.jobsite.employer.domain.model.FieldLimits;
import org.jobsite.employer.domain.port.TaxonomyReader;
import org.jobsite.employer.domain.repository.EmployerRepository;

/** Replaces the profile; #21c with {@code changedFields}, nothing when unchanged (AC-20). */
public final class UpdateCompanyProfileHandler
    implements CommandHandler<UpdateCompanyProfileCommand, Void> {

  private final EmployerRepository employers;
  private final TaxonomyReader taxonomy;
  private final EventPublisher events;
  private final Clock clock;

  public UpdateCompanyProfileHandler(
      EmployerRepository employers, TaxonomyReader taxonomy, EventPublisher events, Clock clock) {
    this.employers = Objects.requireNonNull(employers, "employers");
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<UpdateCompanyProfileCommand> commandType() {
    return UpdateCompanyProfileCommand.class;
  }

  @Override
  public Result<Void> handle(UpdateCompanyProfileCommand c) {
    Result<Void> lengths =
        FieldLimits.checkProfile(
            c.name(),
            c.description(),
            c.industryCode(),
            c.companySizeCode(),
            c.address(),
            c.website());
    if (lengths.isFailure()) {
      return lengths;
    }
    Result<Employer> loaded = Employers.loadAsOwner(employers, c.id(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    if (c.name() == null || c.name().isBlank()) {
      return Result.failure(EmployerErrors.fieldInvalid("name"));
    }
    Result<Void> valid =
        Employers.checkWebsite(c.website())
            .flatMap(v -> Employers.checkCodes(taxonomy, c.industryCode(), c.companySizeCode()));
    if (valid.isFailure()) {
      return valid;
    }
    Employer e = loaded.value();
    CompanyProfile updated =
        new CompanyProfile(
            c.name().trim(),
            c.description(),
            c.industryCode(),
            c.companySizeCode(),
            c.address(),
            c.website());
    if (updated.changedFields(e.profile()).isEmpty()) {
      return Result.success();
    }
    e.updateProfile(updated, clock.instant());
    return employers.save(e).onSuccess(v -> DomainEvents.publish(events, e));
  }
}
