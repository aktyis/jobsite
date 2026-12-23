package org.jobsite.applicationtracking.domain.repository;

import java.util.List;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Read side: lists newest first (submittedAt desc, id desc). The employer list excludes purged
 * applications and applicants hidden by #9; the seeker list shows everything of the seeker.
 */
public interface ApplicationReadRepository {

  List<Application> pageOfSeeker(JobSeekerId seeker, int offset, int limit);

  long countOfSeeker(JobSeekerId seeker);

  /** {@code job} and {@code status} may be null (no filter). */
  List<Application> pageForEmployer(
      EmployerId employer, JobPostingId job, ApplicationStatus status, int offset, int limit);

  long countForEmployer(EmployerId employer, JobPostingId job, ApplicationStatus status);

  /** Ids of SUBMITTED and VIEWED applications of the job, oldest first, at most {@code limit}. */
  List<ApplicationId> findOpenIdsByJob(JobPostingId job, int limit);
}
