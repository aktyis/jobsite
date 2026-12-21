package org.jobsite.jobseekerprofile.application.subscriber;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * #36: writes one retired-skill task per holder (Q-BC04-PL-03); the {@code RetiredSkillFlagRunner}
 * flags each seeker in its own transaction.
 */
public final class OnTaxonomyUpdated implements IntegrationEventHandler<TaxonomyUpdated> {

  private final JobSeekerRepository seekers;
  private final RetiredSkillTaskRepository tasks;
  private final Clock clock;

  public OnTaxonomyUpdated(
      JobSeekerRepository seekers, RetiredSkillTaskRepository tasks, Clock clock) {
    this.seekers = seekers;
    this.tasks = tasks;
    this.clock = clock;
  }

  @Override
  public Class<TaxonomyUpdated> eventType() {
    return TaxonomyUpdated.class;
  }

  @Override
  public String name() {
    return "job-seeker-profile.TaxonomyUpdatedHandler";
  }

  @Override
  public Result<Void> handle(EventEnvelope<TaxonomyUpdated> envelope) {
    TaxonomyUpdated e = envelope.payload();
    Set<SkillCode> retired = new LinkedHashSet<>();
    for (TaxonomyChange c : e.changes()) {
      if (c.itemType() == TaxonomyItemType.SKILL && c.changeType() == ChangeType.RETIRED) {
        SkillCode.of(c.code()).onSuccess(retired::add);
      }
    }
    if (retired.isEmpty()) {
      return Result.success();
    }
    Instant now = clock.instant();
    for (JobSeekerId id : seekers.findIdsHoldingSkills(retired)) {
      tasks.addIfAbsent(new RetiredSkillTask(id, e.taxonomyVersion(), retired, now));
    }
    return Result.success();
  }
}
