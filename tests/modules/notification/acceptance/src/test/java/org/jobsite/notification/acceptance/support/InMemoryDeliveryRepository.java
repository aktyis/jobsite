package org.jobsite.notification.acceptance.support;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.repository.DeliveryLogReadRepository;
import org.jobsite.notification.domain.repository.DeliveryRepository;

/**
 * In-memory deliveries. {@code insertIfAbsent} is {@code uq_delivery_source (source event,
 * recipient, type, channel)} for rows with a source event (INV-BC15-01); {@code claimDue} is the
 * worker's claim: PENDING rows with {@code nextAttemptAt <= now}, oldest first, whose {@code
 * nextAttemptAt} is moved forward by the lease (package §7, plan Q-BC15-P03). The log search is
 * newest first (createdAt desc, id desc).
 */
public final class InMemoryDeliveryRepository extends MapStore<UUID, Delivery>
    implements DeliveryRepository, DeliveryLogReadRepository {

  @Override
  public Optional<Delivery> findById(DeliveryId id) {
    return Optional.ofNullable(rows.get(id.value()));
  }

  @Override
  public boolean insertIfAbsent(Delivery delivery) {
    if (delivery.sourceEventId() != null) {
      boolean duplicate =
          rows.values().stream()
              .anyMatch(r ->
                  delivery.sourceEventId().equals(r.sourceEventId())
                      && r.recipientId().equals(delivery.recipientId())
                      && r.type() == delivery.type()
                      && r.channel() == delivery.channel());
      if (duplicate) {
        return false;
      }
    }
    rows.put(delivery.id().value(), delivery);
    countSave();
    return true;
  }

  @Override
  public void save(Delivery delivery) {
    rows.put(delivery.id().value(), delivery);
    countSave();
  }

  @Override
  public List<Delivery> findByRecipientSince(UserAccountId recipient, Instant since) {
    return rows.values().stream()
        .filter(d -> d.recipientId().equals(recipient) && !d.createdAt().isBefore(since))
        .toList();
  }

  @Override
  public List<Delivery> findByRecipient(UserAccountId recipient) {
    return rows.values().stream().filter(d -> d.recipientId().equals(recipient)).toList();
  }

  @Override
  public List<DeliveryId> claimDue(Instant now, Duration lease, int limit) {
    List<Delivery> due =
        rows.values().stream()
            .filter(d -> d.status() == DeliveryStatus.PENDING)
            .filter(d -> d.nextAttemptAt() != null && !d.nextAttemptAt().isAfter(now))
            .sorted(
                Comparator.comparing(Delivery::nextAttemptAt).thenComparing(d -> d.id().value()))
            .limit(limit)
            .toList();
    due.forEach(d -> d.leaseUntil(now.plus(lease)));
    return due.stream().map(Delivery::id).toList();
  }

  @Override
  public int anonymiseForRecipient(UserAccountId recipient) {
    List<Delivery> mine = findByRecipient(recipient);
    mine.forEach(Delivery::anonymise);
    return mine.size();
  }

  @Override
  public Page<Delivery> search(DeliveryFilter filter, int page, int size) {
    List<Delivery> hits =
        rows.values().stream()
            .filter(d -> filter.recipient() == null || d.recipientId().equals(filter.recipient()))
            .filter(d -> filter.type() == null || d.type() == filter.type())
            .filter(d -> filter.channel() == null || d.channel() == filter.channel())
            .filter(d -> filter.status() == null || d.status() == filter.status())
            .filter(d -> filter.from() == null || !d.createdAt().isBefore(filter.from()))
            .filter(d -> filter.to() == null || !d.createdAt().isAfter(filter.to()))
            .sorted(
                Comparator.comparing(Delivery::createdAt)
                    .thenComparing(d -> d.id().value())
                    .reversed())
            .toList();
    List<Delivery> items = hits.stream().skip((long) page * size).limit(size).toList();
    return new Page<>(items, page, size, hits.size());
  }

  // ---- test access

  public List<Delivery> all() {
    return List.copyOf(rows.values());
  }

  public int size() {
    return rows.size();
  }
}
