package org.jobsite.notification.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.notification.domain.model.DeletionConfirmation;

/** The deletion snapshots, one per seeker (XR-36). */
public interface DeletionConfirmationRepository {

  Optional<DeletionConfirmation> findById(JobSeekerId id);

  /** False when the seeker already has a row. */
  boolean insertIfAbsent(DeletionConfirmation confirmation);

  void save(DeletionConfirmation confirmation);

  /** Seekers whose snapshot is not erased and was captured before {@code capturedBefore}. */
  List<JobSeekerId> findSweepable(Instant capturedBefore);
}
