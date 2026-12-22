package org.jobsite.matching.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.TalentPool;

/** Talent pools by employer. */
public interface TalentPoolRepository {

  /** The pool, or an empty unsaved pool if the employer has none yet. */
  TalentPool findById(EmployerId employer);

  void save(TalentPool pool);

  List<TalentPool> findContaining(JobSeekerId seeker);

  Optional<TalentPool> findFirstContaining(JobSeekerId seeker);
}
