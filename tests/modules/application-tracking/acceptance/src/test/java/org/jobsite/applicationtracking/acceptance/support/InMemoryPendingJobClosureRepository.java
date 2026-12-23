package org.jobsite.applicationtracking.acceptance.support;

import java.util.List;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** In-memory work items keyed by the job posting id (the primary key of the table). */
public final class InMemoryPendingJobClosureRepository
    extends MapStore<JobPostingId, PendingJobClosure> implements PendingJobClosureRepository {

  @Override
  public void upsert(PendingJobClosure closure) {
    rows.put(closure.jobPostingId(), closure);
    countSave();
  }

  @Override
  public List<PendingJobClosure> findAll() {
    return List.copyOf(rows.values());
  }

  @Override
  public void delete(JobPostingId jobPostingId) {
    rows.remove(jobPostingId);
  }

  public int size() {
    return rows.size();
  }

  public PendingJobClosure of(JobPostingId job) {
    return rows.get(job);
  }
}
