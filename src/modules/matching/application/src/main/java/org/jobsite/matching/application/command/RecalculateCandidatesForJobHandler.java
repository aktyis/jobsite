package org.jobsite.matching.application.command;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RecalculationSummary;
import org.jobsite.matching.domain.model.ScoringResult;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.TaskType;

/** One chunk of the recalculation of a job against every active seeker with a profile. */
public final class RecalculateCandidatesForJobHandler
    implements CommandHandler<RecalculateCandidatesForJob, RecalculationChunk> {

  private static final RecalculationChunk DONE =
      new RecalculationChunk(RecalculationSummary.none(), null, false);

  private final CommandDependencies d;
  private final WithdrawMatchesForJobHandler withdraw;

  public RecalculateCandidatesForJobHandler(
      CommandDependencies deps, WithdrawMatchesForJobHandler withdraw) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.withdraw = Objects.requireNonNull(withdraw, "withdraw");
  }

  @Override
  public Class<RecalculateCandidatesForJob> commandType() {
    return RecalculateCandidatesForJob.class;
  }

  @Override
  public Result<RecalculationChunk> handle(RecalculateCandidatesForJob c) {
    Optional<JobMatchingView> found = d.jobViews().findById(c.id());
    if (found.isEmpty()) {
      return Result.success(DONE);
    }
    JobMatchingView job = found.get();
    if (!job.recommendable()) {
      Result<Integer> withdrawn = withdraw.handle(new WithdrawMatchesForJob(c.id()));
      int n = withdrawn.value();
      return Result.success(
          new RecalculationChunk(new RecalculationSummary(0, 0, n, 1), null, n == d.chunkSize()));
    }
    PolicyVersion policy = d.policies().load().activeVersion();
    Instant now = d.clock().instant();
    List<SeekerMatchingView> page = d.seekerViews().findActiveWithProfile(c.after(), d.chunkSize());
    // INV-BC11-36: lock the chunk's seekers in ascending id order (a purge holds one lock only, so
    // no cycle), then read the tombstones: a purge that commits later cannot leave a match behind.
    page.stream()
        .map(SeekerMatchingView::jobSeekerId)
        .sorted(java.util.Comparator.comparing(id -> id.value().toString()))
        .forEach(d.seekerLock()::lock);
    Set<JobSeekerId> purged =
        d.purged().purgedAmong(page.stream().map(SeekerMatchingView::jobSeekerId).toList());
    List<SeekerMatchingView> seekers =
        page.stream().filter(v -> !purged.contains(v.jobSeekerId())).toList();
    Map<JobSeekerId, Match> existing = new HashMap<>();
    for (Match m :
        d.matches()
            .findByJobAndSeekers(
                c.id(), seekers.stream().map(SeekerMatchingView::jobSeekerId).toList())) {
      existing.put(m.id().jobSeekerId(), m);
    }
    List<Match> changed = new ArrayList<>();
    for (SeekerMatchingView seeker : seekers) {
      ScoringResult result =
          d.scoring().calculate(seeker.seekerInput(), job.profile(), job.profileVersion(), policy);
      Match match = existing.get(seeker.jobSeekerId());
      if (match == null) {
        match =
            Match.compute(
                new MatchId(seeker.jobSeekerId(), c.id()),
                job.employerId(),
                result,
                policy.threshold(),
                now);
      } else if (!match.recalculate(result, policy.threshold(), now)) {
        continue;
      }
      changed.add(match);
    }
    int crossed = MatchWriter.saveAndPublish(changed, d);
    if (!changed.isEmpty() && job.employerId() != null) {
      d.tasks().enqueue(TaskType.SHORTLIST, c.id().value(), now);
    }
    boolean more = page.size() == d.chunkSize();
    UUID next = more ? page.get(page.size() - 1).jobSeekerId().value() : null;
    return Result.success(
        new RecalculationChunk(
            new RecalculationSummary(changed.size(), crossed, 0, 1), next, more));
  }
}
