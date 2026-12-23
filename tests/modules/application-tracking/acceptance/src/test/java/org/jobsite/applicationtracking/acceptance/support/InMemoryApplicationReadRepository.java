package org.jobsite.applicationtracking.acceptance.support;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * The read side as a view over the write-side stores (one source of truth, never a copy). It
 * reproduces the two exclusions the real SQL applies to the employer list (purged applications,
 * applicants hidden by #9); the 404 for an employer's open / status change on a hidden or purged
 * application is NOT decided here but by the handlers (the fake has no say in it), and the real SQL
 * is proven by the integration tests.
 */
public final class InMemoryApplicationReadRepository implements ApplicationReadRepository {

  private static final Comparator<Application> NEWEST_FIRST =
      Comparator.comparing(Application::submittedAt)
          .reversed()
          .thenComparing(a -> a.id().value(), Comparator.reverseOrder());

  private final InMemoryApplicationRepository applications;
  private final InMemoryApplicantVisibilityRepository visibility;

  public InMemoryApplicationReadRepository(
      InMemoryApplicationRepository applications,
      InMemoryApplicantVisibilityRepository visibility) {
    this.applications = applications;
    this.visibility = visibility;
  }

  private List<Application> ofSeeker(JobSeekerId seeker) {
    return applications.all().stream()
        .filter(a -> seeker.equals(a.jobSeekerId()))
        .sorted(NEWEST_FIRST)
        .toList();
  }

  private List<Application> forEmployer(
      EmployerId employer, JobPostingId job, ApplicationStatus status) {
    Predicate<Application> visible =
        a -> !a.purged() && a.jobSeekerId() != null && !visibility.isHidden(a.jobSeekerId());
    return applications.all().stream()
        .filter(a -> employer.equals(a.employerId()))
        .filter(a -> job == null || job.equals(a.jobPostingId()))
        .filter(a -> status == null || status == a.status())
        .filter(visible)
        .sorted(NEWEST_FIRST)
        .toList();
  }

  private static List<Application> slice(List<Application> rows, int offset, int limit) {
    return rows.stream().skip(offset).limit(limit).toList();
  }

  @Override
  public List<Application> pageOfSeeker(JobSeekerId seeker, int offset, int limit) {
    return slice(ofSeeker(seeker), offset, limit);
  }

  @Override
  public long countOfSeeker(JobSeekerId seeker) {
    return ofSeeker(seeker).size();
  }

  @Override
  public List<Application> pageForEmployer(
      EmployerId employer, JobPostingId job, ApplicationStatus status, int offset, int limit) {
    return slice(forEmployer(employer, job, status), offset, limit);
  }

  @Override
  public long countForEmployer(EmployerId employer, JobPostingId job, ApplicationStatus status) {
    return forEmployer(employer, job, status).size();
  }

  @Override
  public List<ApplicationId> findOpenIdsByJob(JobPostingId job, int limit) {
    return applications.all().stream()
        .filter(a -> Objects.equals(job, a.jobPostingId()))
        .filter(a ->
            a.status() == ApplicationStatus.SUBMITTED || a.status() == ApplicationStatus.VIEWED)
        .sorted(Comparator.comparing(Application::submittedAt).thenComparing(a -> a.id().value()))
        .limit(limit)
        .map(Application::id)
        .toList();
  }
}
