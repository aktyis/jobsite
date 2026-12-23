package org.jobsite.applicationtracking.domain.repository;

import java.util.List;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Work items of the closure worker; the primary key is the job (redelivery is idempotent). */
public interface PendingJobClosureRepository {

  void upsert(PendingJobClosure closure);

  List<PendingJobClosure> findAll();

  void delete(JobPostingId jobPostingId);
}
