package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RecalculationSummary;
import org.jobsite.matching.domain.model.ScoringInput;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/**
 * One chunk of the recalculation of a seeker (G-XQ-19: at most the chunk size of independent
 * matches in one transaction). A deactivated seeker, or one without a profile, has the matches
 * withdrawn instead.
 */
public final class RecalculateMatchesForSeekerHandler
    implements CommandHandler<RecalculateMatchesForSeeker, RecalculationChunk> {

  private static final RecalculationChunk DONE =
      new RecalculationChunk(RecalculationSummary.none(), null, false);

  private final CommandDependencies d;
  private final PurgedSeekerGuard guard;

  public RecalculateMatchesForSeekerHandler(CommandDependencies deps, PurgedSeekerGuard guard) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.guard = Objects.requireNonNull(guard, "guard");
  }

  @Override
  public Class<RecalculateMatchesForSeeker> commandType() {
    return RecalculateMatchesForSeeker.class;
  }

  @Override
  public Result<RecalculationChunk> handle(RecalculateMatchesForSeeker c) {
    if (guard.blocks(c.id(), "RecalculateMatchesForSeeker")) {
      return Result.success(DONE);
    }
    Optional<SeekerMatchingView> found = d.seekerViews().findById(c.id());
    if (found.isEmpty()) {
      return Result.success(DONE);
    }
    SeekerMatchingView view = found.get();
    if (!view.active() || view.profile() == null) {
      return withdraw(c.id());
    }
    return compute(c, view);
  }

  private Result<RecalculationChunk> withdraw(JobSeekerId seeker) {
    List<Match> live =
        d.matches().findBySeeker(seeker).stream()
            .filter(m -> m.state() != MatchState.WITHDRAWN)
            .limit(d.chunkSize())
            .toList();
    live.forEach(Match::withdraw);
    if (!live.isEmpty()) {
      d.matches().saveAll(live);
    }
    return Result.success(
        new RecalculationChunk(
            new RecalculationSummary(0, 0, live.size(), 1), null, live.size() == d.chunkSize()));
  }

  private Result<RecalculationChunk> compute(
      RecalculateMatchesForSeeker c, SeekerMatchingView view) {
    PolicyVersion policy = d.policies().load().activeVersion();
    Instant now = d.clock().instant();
    List<JobMatchingView> jobs =
        d.jobViews().findRecommendableWithProfile(c.after(), d.chunkSize());
    Map<JobPostingId, Match> existing = new HashMap<>();
    for (Match m :
        d.matches()
            .findBySeekerAndJobs(
                c.id(), jobs.stream().map(JobMatchingView::jobPostingId).toList())) {
      existing.put(m.id().jobPostingId(), m);
    }
    ScoringInput input = view.seekerInput();
    List<Match> changed = new ArrayList<>();
    Set<JobPostingId> shortlistJobs = new LinkedHashSet<>();
    for (JobMatchingView job : jobs) {
      ScoringResult result =
          d.scoring().calculate(input, job.profile(), job.profileVersion(), policy);
      Match match = existing.get(job.jobPostingId());
      if (match == null) {
        match =
            Match.compute(
                new MatchId(c.id(), job.jobPostingId()),
                job.employerId(),
                result,
                policy.threshold(),
                now);
      } else if (!match.recalculate(result, policy.threshold(), now)) {
        continue;
      }
      changed.add(match);
      if (job.employerId() != null) {
        shortlistJobs.add(job.jobPostingId());
      }
    }
    int crossed = MatchWriter.saveAndPublish(changed, d);
    for (JobPostingId job : shortlistJobs) {
      d.tasks().enqueue(TaskType.SHORTLIST, job.value(), now);
    }
    boolean more = jobs.size() == d.chunkSize();
    UUID next = more ? jobs.get(jobs.size() - 1).jobPostingId().value() : null;
    return Result.success(
        new RecalculationChunk(
            new RecalculationSummary(changed.size(), crossed, 0, 1), next, more));
  }
}
