package org.jobsite.taxonomy.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.ReleaseVersionTakenException;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.jobsite.taxonomy.domain.policy.ReleaseVersionPolicy;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.domain.service.ReleaseApplier;
import org.jobsite.taxonomy.domain.service.ReleasePlan;
import org.jobsite.taxonomy.domain.service.TaxonomyReleaseFactory;

/**
 * {@link PublishTaxonomyReleaseCommand} (BC-02 §14.1; named multi-aggregate transaction G-XQ-19):
 * locks the OPEN change set (Q-BC02-P07), applies it as release {@code current + 1}, saves items,
 * release and change set, and writes one {@code TaxonomyUpdated} (#36) to the outbox — all in the
 * bus transaction.
 */
public final class PublishTaxonomyReleaseHandler
    implements CommandHandler<PublishTaxonomyReleaseCommand, TaxonomyVersion> {

  private final Drafting drafting;
  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;
  private final TaxonomyChangeSetRepository changeSets;
  private final TaxonomyReleaseRepository releases;
  private final ReleaseApplier applier;
  private final Clock clock;
  private final EventPublisher events;
  private final ReleaseVersionPolicy versions = new ReleaseVersionPolicy();
  private final TaxonomyReleaseFactory factory = new TaxonomyReleaseFactory();

  PublishTaxonomyReleaseHandler(
      Drafting drafting,
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists,
      TaxonomyChangeSetRepository changeSets,
      TaxonomyReleaseRepository releases,
      ReleaseApplier applier,
      Clock clock,
      EventPublisher events) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
    this.releases = Objects.requireNonNull(releases, "releases");
    this.applier = Objects.requireNonNull(applier, "applier");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.events = Objects.requireNonNull(events, "events");
  }

  @Override
  public Class<PublishTaxonomyReleaseCommand> commandType() {
    return PublishTaxonomyReleaseCommand.class;
  }

  @Override
  public Result<TaxonomyVersion> handle(PublishTaxonomyReleaseCommand c) {
    Result<Void> allowed = drafting.authorize(c.actor());
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    var open = changeSets.findOpen();
    if (open.isEmpty() || open.get().isEmpty()) {
      return Result.failure(TaxonomyErrors.changeSetEmpty());
    }
    var locked = changeSets.findByIdForUpdate(open.get().id());
    if (locked.isEmpty() || locked.get().status() != ChangeSetStatus.OPEN) {
      return Result.failure(TaxonomyErrors.concurrentPublish());
    }
    TaxonomyChangeSet changeSet = locked.get();
    if (changeSet.isEmpty()) {
      return Result.failure(TaxonomyErrors.changeSetEmpty());
    }
    TaxonomyVersion version = versions.next(releases.latestVersion());
    Result<ReleasePlan> plan = applier.apply(changeSet, version);
    if (plan.isFailure()) {
      return Result.failure(plan.error());
    }
    Result<TaxonomyRelease> release =
        factory.create(
            version, plan.value().changes(), c.actor().userAccountId(), changeSet.id(), clock);
    if (release.isFailure()) {
      return Result.failure(release.error());
    }
    Result<Void> published = changeSet.markPublished(version, clock.instant());
    if (published.isFailure()) {
      return Result.failure(published.error());
    }
    try {
      plan.value().skills().forEach(skills::save);
      plan.value().occupations().forEach(occupations::save);
      plan.value().trainingPrograms().forEach(trainingPrograms::save);
      plan.value().referenceLists().forEach(referenceLists::save);
      releases.save(release.value());
      changeSets.save(changeSet);
    } catch (ReleaseVersionTakenException | TaxonomyWriteConflictException e) {
      // Q-BC02-P07: a lost race (version PK, optimistic lock, unique index) is a concurrent
      // publish.
      return Result.failure(TaxonomyErrors.concurrentPublish());
    }
    events.publish(new TaxonomyUpdated(version, ContractViews.changes(plan.value().changes())));
    return Result.success(version);
  }
}
