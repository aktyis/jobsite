package org.jobsite.notification.acceptance.support;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;

/** In-memory snapshot rows; {@code insertIfAbsent} is the primary key (XR-36). */
public final class InMemoryDeletionConfirmationRepository
    extends MapStore<JobSeekerId, DeletionConfirmation> implements DeletionConfirmationRepository {

  @Override
  public Optional<DeletionConfirmation> findById(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public boolean insertIfAbsent(DeletionConfirmation confirmation) {
    if (rows.containsKey(confirmation.jobSeekerId())) {
      return false;
    }
    rows.put(confirmation.jobSeekerId(), confirmation);
    countSave();
    return true;
  }

  @Override
  public void save(DeletionConfirmation confirmation) {
    rows.put(confirmation.jobSeekerId(), confirmation);
    countSave();
  }

  @Override
  public List<JobSeekerId> findSweepable(Instant capturedBefore) {
    return rows.values().stream()
        .filter(c -> c.erasedAt() == null && c.capturedAt().isBefore(capturedBefore))
        .map(DeletionConfirmation::jobSeekerId)
        .toList();
  }

  // ---- test access

  public DeletionConfirmation get(JobSeekerId id) {
    return findById(id).orElseThrow(() -> new AssertionError("no snapshot row for " + id));
  }

  public boolean contains(JobSeekerId id) {
    return rows.containsKey(id);
  }

  public int size() {
    return rows.size();
  }
}
