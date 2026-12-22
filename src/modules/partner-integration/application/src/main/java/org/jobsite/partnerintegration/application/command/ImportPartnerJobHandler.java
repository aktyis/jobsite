package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.Attempt;
import org.jobsite.partnerintegration.domain.model.ExternalJobRef;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.RowOutcome;
import org.jobsite.partnerintegration.domain.model.TaggedJob;
import org.jobsite.partnerintegration.domain.repository.ExternalJobReferenceRepository;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;
import org.jobsite.partnerintegration.domain.service.PartnerJobImporter;
import org.jobsite.partnerintegration.domain.service.PayloadHasher;

/**
 * One row (package §14.1 steps 4-6, Q-BC08-P07): importJob, then the hash check, then #35 and the
 * hash upsert in one transaction. A refused or unchanged row writes nothing. The partner is not
 * saved (no state change), so a concurrent {@code suspend} never collides with a long run
 * (Q-BC08-P07). The aggregate's events are pulled on every outcome so none leaks into a later row.
 */
public final class ImportPartnerJobHandler
    implements CommandHandler<ImportPartnerJobCommand, RowOutcome> {

  private final PartnerJobSiteRepository partners;
  private final ExternalJobReferenceRepository references;
  private final PartnerJobImporter importer;
  private final PayloadHasher hasher;
  private final EventPublisher events;
  private final Clock clock;

  public ImportPartnerJobHandler(
      PartnerJobSiteRepository partners,
      ExternalJobReferenceRepository references,
      PartnerJobImporter importer,
      PayloadHasher hasher,
      EventPublisher events,
      Clock clock) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.references = Objects.requireNonNull(references, "references");
    this.importer = Objects.requireNonNull(importer, "importer");
    this.hasher = Objects.requireNonNull(hasher, "hasher");
    this.events = Objects.requireNonNull(events, "events");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<ImportPartnerJobCommand> commandType() {
    return ImportPartnerJobCommand.class;
  }

  @Override
  public Result<RowOutcome> handle(ImportPartnerJobCommand c) {
    Optional<PartnerJobSite> found = partners.findById(c.partnerId());
    if (found.isEmpty()) {
      return Result.failure(PartnerIntegrationErrors.notFound());
    }
    PartnerJobSite partner = found.get();
    partner.pullEvents();
    Instant now = clock.instant();
    Attempt<TaggedJob> attempt = importer.prepare(partner, c.raw());
    if (!attempt.isOk()) {
      return Result.success(
          new RowOutcome.Rejected(
              attempt.rejection().code(),
              attempt.rejection().field(),
              attempt.rejection().message()));
    }
    TaggedJob tagged = attempt.value();
    ExternalJobRef ref = tagged.ref();
    String hash = hasher.hash(tagged);
    if (!c.ignoreUnchangedHash()
        && references.findHash(c.partnerId(), ref).filter(hash::equals).isPresent()) {
      return Result.success(new RowOutcome.Unchanged(ref));
    }
    Result<Void> recorded = partner.recordImported(tagged, now);
    if (recorded.isFailure()) {
      return Result.success(
          new RowOutcome.Rejected(recorded.error().code(), null, recorded.error().message()));
    }
    for (DomainEvent e : partner.pullEvents()) {
      DomainEvents.map(e).ifPresent(events::publish);
    }
    references.upsert(c.partnerId(), ref, hash, now);
    return Result.success(new RowOutcome.Accepted(ref));
  }
}
