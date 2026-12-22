package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.matching.domain.event.ShortlistRegenerated;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.Shortlist;
import org.jobsite.matching.domain.model.ShortlistRefresh;
import org.jobsite.matching.domain.service.CandidateRanker;
import org.jobsite.matching.domain.service.ShortlistGenerator;

/** Regenerates the shortlist of a job from its ranked candidates (INV-BC11-13..15, 23). */
public final class GenerateShortlistHandler
    implements CommandHandler<GenerateShortlist, Optional<Integer>> {

  private static final int PAGE = 500;

  private final CommandDependencies d;
  private final CandidateRanker ranker = new CandidateRanker();
  private final ShortlistGenerator generator = new ShortlistGenerator();

  public GenerateShortlistHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<GenerateShortlist> commandType() {
    return GenerateShortlist.class;
  }

  @Override
  public Result<Optional<Integer>> handle(GenerateShortlist c) {
    Optional<JobMatchingView> found = d.jobViews().findById(c.id());
    if (found.isEmpty() || found.get().employerId() == null || found.get().profile() == null) {
      return Result.success(Optional.empty());
    }
    JobMatchingView job = found.get();
    PolicyVersion policy = d.policies().load().activeVersion();
    Instant now = d.clock().instant();
    Shortlist shortlist =
        d.shortlists().findById(c.id()).orElseGet(() -> Shortlist.open(c.id(), job.employerId()));
    Optional<JobQualificationRequirement> requirement = d.qualifications().findById(c.id());
    int wanted =
        policy.shortlistSize().value()
            + shortlist.entries().size()
            + shortlist.manuallyRemoved().size();
    List<JobSeekerId> eligible = new ArrayList<>();
    int offset = 0;
    while (eligible.size() < wanted) {
      List<Match> page = d.matches().findAboveThresholdByJob(c.id(), offset, PAGE);
      if (page.isEmpty()) {
        break;
      }
      Map<JobSeekerId, SeekerMatchingView> seekers = new HashMap<>();
      for (SeekerMatchingView v :
          d.seekerViews().findByIds(page.stream().map(m -> m.id().jobSeekerId()).toList())) {
        seekers.put(v.jobSeekerId(), v);
      }
      eligible.addAll(generator.eligibleRanking(ranker.rankCandidates(page, seekers, requirement)));
      if (page.size() < PAGE) {
        break;
      }
      offset += PAGE;
    }
    ShortlistRefresh refresh =
        shortlist.regenerate(eligible, policy.shortlistSize(), policy.number(), now);
    shortlist.setActiveView(!job.archived());
    d.shortlists().save(shortlist);
    for (var event : shortlist.pullDomainEvents()) {
      if (event instanceof ShortlistRegenerated regenerated) {
        d.events()
            .publish(
                new ShortlistGenerated(
                    c.id().value(), c.id(), job.employerId(), regenerated.candidateCount()));
      }
    }
    return Result.success(Optional.of(refresh.generatedCount()));
  }
}
