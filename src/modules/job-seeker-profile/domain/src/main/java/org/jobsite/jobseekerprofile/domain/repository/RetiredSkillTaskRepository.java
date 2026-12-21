package org.jobsite.jobseekerprofile.domain.repository;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;

/** Work queue of retired-skill flagging (Q-BC04-PL-03). */
public interface RetiredSkillTaskRepository {

  /** Keyed by seeker + taxonomy version; an existing task is kept. */
  void addIfAbsent(RetiredSkillTask task);

  List<RetiredSkillTask> findBatch(int limit);

  void delete(JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion);
}
