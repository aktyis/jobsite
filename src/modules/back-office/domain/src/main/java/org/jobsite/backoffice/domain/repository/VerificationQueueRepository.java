package org.jobsite.backoffice.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** The employer verification work queue. */
public interface VerificationQueueRepository {

  Optional<VerificationQueueEntry> find(EmployerId employerId);

  /** Insert or update (upsert on the employer id). */
  void save(VerificationQueueEntry entry);

  void delete(EmployerId employerId);

  /** Oldest first; {@code state} may be null. */
  PagedItems<VerificationQueueEntry> page(QueueState state, int page, int size);

  Optional<VerificationQueueEntry> oldest();

  /** Entries whose SLA warning was not yet logged. */
  List<VerificationQueueEntry> findUnwarned();

  void markWarned(EmployerId employerId, Instant at);
}
