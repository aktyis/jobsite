package org.jobsite.applicationtracking.acceptance.support;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * In-memory write side of the {@code Application} aggregate. It stores the aggregate instance
 * itself, so a handler that mutates the loaded aggregate and saves it is seen by the tests; the
 * harness does not roll such in-place changes back (see the trace, risks).
 */
public final class InMemoryApplicationRepository extends MapStore<ApplicationId, Application>
    implements ApplicationRepository {

  @Override
  public Optional<Application> findById(ApplicationId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public void save(Application application) {
    rows.put(application.id(), application);
    countSave();
  }

  @Override
  public void saveAll(Collection<Application> applications) {
    applications.forEach(this::save);
  }

  @Override
  public boolean existsBySeekerAndJob(JobSeekerId seeker, JobPostingId job) {
    return rows.values().stream()
        .anyMatch(a -> seeker.equals(a.jobSeekerId()) && job.equals(a.jobPostingId()));
  }

  @Override
  public List<Application> findBySeeker(JobSeekerId seeker) {
    return rows.values().stream().filter(a -> seeker.equals(a.jobSeekerId())).toList();
  }

  // ---- test access (read-back is allowed, Foundations §10.3)

  public Application get(ApplicationId id) {
    return findById(id).orElseThrow(() -> new AssertionError("no application " + id));
  }

  public List<Application> all() {
    return List.copyOf(rows.values());
  }

  public int size() {
    return rows.size();
  }

  public boolean contains(ApplicationId id) {
    return rows.containsKey(id);
  }
}
