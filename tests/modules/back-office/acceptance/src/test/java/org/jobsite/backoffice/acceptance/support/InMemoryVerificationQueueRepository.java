package org.jobsite.backoffice.acceptance.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * In-memory {@code verification_queue_entry}. {@link #markWarned} replaces nothing in the stored
 * aggregate: the fake keeps the warned instants beside it, so a monitor that forgets {@code
 * markWarned} is caught by {@link #findUnwarned()} still returning the entry.
 */
public final class InMemoryVerificationQueueRepository
    extends MapStore<UUID, VerificationQueueEntry> implements VerificationQueueRepository {

  private java.util.Map<UUID, Instant> warned = new java.util.HashMap<>();

  private static final Comparator<VerificationQueueEntry> OLDEST_FIRST =
      Comparator.comparing(VerificationQueueEntry::enqueuedAt)
          .thenComparing(e -> e.employerId().value());

  @Override
  public Optional<VerificationQueueEntry> find(EmployerId employerId) {
    return Optional.ofNullable(rows.get(employerId.value()));
  }

  @Override
  public void save(VerificationQueueEntry entry) {
    rows.put(entry.employerId().value(), entry);
    countSave();
  }

  @Override
  public void delete(EmployerId employerId) {
    rows.remove(employerId.value());
    warned.remove(employerId.value());
  }

  @Override
  public PagedItems<VerificationQueueEntry> page(QueueState state, int page, int size) {
    return Slices.page(
        rows.values().stream()
            .filter(e -> state == null || e.state() == state)
            .sorted(OLDEST_FIRST)
            .toList(),
        page,
        size);
  }

  @Override
  public Optional<VerificationQueueEntry> oldest() {
    return rows.values().stream().min(OLDEST_FIRST);
  }

  @Override
  public List<VerificationQueueEntry> findUnwarned() {
    return rows.values().stream()
        .filter(e -> !warned.containsKey(e.employerId().value()) && e.slaWarnedAt() == null)
        .sorted(OLDEST_FIRST)
        .toList();
  }

  @Override
  public void markWarned(EmployerId employerId, Instant at) {
    warned.put(employerId.value(), at);
  }

  public boolean contains(EmployerId employer) {
    return rows.containsKey(employer.value());
  }

  public Optional<Instant> warnedAt(EmployerId employer) {
    return Optional.ofNullable(warned.get(employer.value()));
  }

  @Override
  public Object snapshot() {
    return new Object[] {super.snapshot(), new java.util.HashMap<>(warned)};
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the pair made by snapshot()
  public void restore(Object snapshot) {
    Object[] pair = (Object[]) snapshot;
    super.restore(pair[0]);
    warned = new java.util.HashMap<>((java.util.Map<UUID, Instant>) pair[1]);
  }
}
