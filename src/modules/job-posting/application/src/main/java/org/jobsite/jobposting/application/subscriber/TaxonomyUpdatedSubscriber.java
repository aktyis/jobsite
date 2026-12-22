package org.jobsite.jobposting.application.subscriber;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.model.CodeType;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/**
 * #36 TaxonomyUpdated: records one flag task per posting that uses a SKILL or OCCUPATION code
 * retired in the release (Q-BC07-P05); the flagging itself is the worker's job.
 */
public final class TaxonomyUpdatedSubscriber implements IntegrationEventHandler<TaxonomyUpdated> {

  public static final String NAME = "job-posting.TaxonomyUpdatedSubscriber";

  private final JobPostingRepository postings;
  private final RetiredCodeFlagTaskRepository tasks;

  public TaxonomyUpdatedSubscriber(JobPostingRepository postings, RetiredCodeFlagTaskRepository tasks) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
  }

  @Override
  public Class<TaxonomyUpdated> eventType() {
    return TaxonomyUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<TaxonomyUpdated> envelope) {
    TaxonomyUpdated e = envelope.payload();
    Set<String> skills = retired(e, TaxonomyItemType.SKILL);
    Set<String> occupations = retired(e, TaxonomyItemType.OCCUPATION);
    Set<JobPostingId> affected = new LinkedHashSet<>();
    if (!skills.isEmpty()) {
      affected.addAll(postings.findUsingCodes(CodeType.SKILL, skills));
    }
    if (!occupations.isEmpty()) {
      affected.addAll(postings.findUsingCodes(CodeType.OCCUPATION, occupations));
    }
    for (JobPostingId id : affected) {
      tasks.addIfAbsent(new RetiredCodeFlagTask(id, e.taxonomyVersion(), skills, occupations));
    }
    return Result.success();
  }

  private static Set<String> retired(TaxonomyUpdated e, TaxonomyItemType type) {
    Set<String> out = new LinkedHashSet<>();
    for (TaxonomyChange c : e.changes()) {
      if (c.itemType() == type && c.changeType() == ChangeType.RETIRED) {
        out.add(c.code());
      }
    }
    return out;
  }
}
