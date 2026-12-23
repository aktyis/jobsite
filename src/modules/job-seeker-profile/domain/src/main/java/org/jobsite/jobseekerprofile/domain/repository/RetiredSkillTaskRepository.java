package org.jobsite.jobseekerprofile.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.function.IntFunction;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;

/** Work queue of retired-skill flagging (Q-BC04-PL-03). */
public interface RetiredSkillTaskRepository {

  /** Keyed by seeker + taxonomy version; an existing task is kept. */
  void addIfAbsent(RetiredSkillTask task);

  List<RetiredSkillTask> findBatch(int limit);

  void delete(JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion);

  /** Tasks whose retry time has come (none postponed past {@code now}), oldest first. */
  default List<RetiredSkillTask> findDue(int limit, Instant now) {
    return findBatch(limit);
  }

  /**
   * Counts one failed attempt and postpones the task until {@code retryAt.apply(attempts)} (arch
   * review S-3).
   *
   * @return the number of failed attempts so far, this one included
   */
  default int recordFailure(
      JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion, IntFunction<Instant> retryAt) {
    return 1;
  }
}
