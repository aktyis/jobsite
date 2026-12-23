package org.jobsite.backoffice.acceptance.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;

/**
 * In-memory {@code admin_follow_up}: unique on (correlationId, action, target); {@link #claim}
 * returns the row only while it is PENDING and due (the locked re-check of rule 11b) and counts the
 * claims.
 */
public final class InMemoryAdminFollowUpRepository extends MapStore<UUID, AdminFollowUp>
    implements AdminFollowUpRepository {

  private int claims;

  @Override
  public boolean insertIfAbsent(AdminFollowUp followUp) {
    boolean exists =
        rows.values().stream()
            .anyMatch(f ->
                f.correlationId().equals(followUp.correlationId())
                    && f.action() == followUp.action()
                    && f.targetUserAccountId().equals(followUp.targetUserAccountId()));
    if (exists) {
      return false;
    }
    rows.put(followUp.id(), followUp);
    countSave();
    return true;
  }

  @Override
  public Optional<AdminFollowUp> findById(UUID id) {
    return Optional.ofNullable(rows.get(id));
  }

  @Override
  public List<UUID> findDueIds(Instant now, int limit) {
    return rows.values().stream()
        .filter(f -> f.status() == FollowUpStatus.PENDING && !f.nextAttemptAt().isAfter(now))
        .sorted(
            Comparator.comparing(AdminFollowUp::nextAttemptAt)
                .thenComparing(AdminFollowUp::createdAt))
        .limit(limit)
        .map(AdminFollowUp::id)
        .toList();
  }

  @Override
  public Optional<AdminFollowUp> claim(UUID id, Instant now) {
    claims++;
    return Optional.ofNullable(rows.get(id))
        .filter(f -> f.status() == FollowUpStatus.PENDING && !f.nextAttemptAt().isAfter(now));
  }

  @Override
  public void save(AdminFollowUp followUp) {
    rows.put(followUp.id(), followUp);
    countSave();
  }

  @Override
  public PagedItems<AdminFollowUp> page(FollowUpStatus status, int page, int size) {
    return Slices.page(
        rows.values().stream()
            .filter(f -> status == null || f.status() == status)
            .sorted(Comparator.comparing(AdminFollowUp::createdAt).reversed())
            .toList(),
        page,
        size);
  }

  public int claimCount() {
    return claims;
  }

  public List<AdminFollowUp> all() {
    return List.copyOf(rows.values());
  }

  /** The follow-ups of one correlation id. */
  public List<AdminFollowUp> forCorrelation(UUID correlationId) {
    return rows.values().stream().filter(f -> f.correlationId().equals(correlationId)).toList();
  }
}
