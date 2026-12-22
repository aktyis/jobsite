package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.event.CandidateSaved;

/** An employer's talent pool (package 5.4). A seeker is in it at most once (INV-BC11-18). */
public final class TalentPool extends AggregateRoot<EmployerId> {

  private final List<TalentPoolMember> members;

  private TalentPool(EmployerId id, List<TalentPoolMember> members, long version) {
    super(id, version);
    this.members = new ArrayList<>(members);
  }

  /** An empty pool that is not yet stored. */
  public static TalentPool empty(EmployerId id) {
    return new TalentPool(id, List.of(), 0L);
  }

  public static TalentPool restore(EmployerId id, List<TalentPoolMember> members, long version) {
    return new TalentPool(id, members, version);
  }

  public List<TalentPoolMember> members() {
    return Collections.unmodifiableList(members);
  }

  public boolean contains(JobSeekerId seeker) {
    return members.stream().anyMatch(m -> m.jobSeekerId().equals(seeker));
  }

  public Result<Void> add(JobSeekerId seeker, UserAccountId by, Instant now) {
    if (contains(seeker)) {
      return Result.failure(MatchingErrors.alreadyInTalentPool());
    }
    members.add(new TalentPoolMember(seeker, now, by));
    raise(new CandidateSaved(id(), seeker, now));
    return Result.success();
  }

  public Result<Void> remove(JobSeekerId seeker) {
    if (!members.removeIf(m -> m.jobSeekerId().equals(seeker))) {
      return Result.failure(MatchingErrors.notInTalentPool());
    }
    return Result.success();
  }

  /** System removal (private seeker, purge). Returns whether the seeker was a member. */
  public boolean dropSeeker(JobSeekerId seeker) {
    return members.removeIf(m -> m.jobSeekerId().equals(seeker));
  }
}
