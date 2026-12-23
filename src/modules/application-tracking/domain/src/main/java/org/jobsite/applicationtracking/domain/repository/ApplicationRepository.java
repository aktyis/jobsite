package org.jobsite.applicationtracking.domain.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Write side of the Application aggregate. {@code save} inserts a new aggregate (version 0) or
 * updates a loaded one under its version; a lost race raises an unchecked optimistic-locking
 * exception, a duplicate (seeker, job) a {@code DuplicateApplicationException}.
 */
public interface ApplicationRepository {

  Optional<Application> findById(ApplicationId id);

  void save(Application application);

  void saveAll(Collection<Application> applications);

  boolean existsBySeekerAndJob(JobSeekerId seeker, JobPostingId job);

  /** The live (not purged) applications of the seeker; bounded by one seeker. */
  List<Application> findBySeeker(JobSeekerId seeker);
}
