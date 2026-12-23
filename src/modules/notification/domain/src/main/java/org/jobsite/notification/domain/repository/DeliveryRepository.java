package org.jobsite.notification.domain.repository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryId;

/** Deliveries (write side). */
public interface DeliveryRepository {

  Optional<Delivery> findById(DeliveryId id);

  /** False when a delivery of the same (source event, recipient, type, channel) exists. */
  boolean insertIfAbsent(Delivery delivery);

  void save(Delivery delivery);

  List<Delivery> findByRecipientSince(UserAccountId recipient, Instant since);

  List<Delivery> findByRecipient(UserAccountId recipient);

  /**
   * Claims up to {@code limit} PENDING deliveries due at {@code now}, oldest first, and leases them
   * until {@code now + lease}: a leased delivery is not returned again before the lease ends. Safe
   * for several nodes.
   */
  List<DeliveryId> claimDue(Instant now, Duration lease, int limit);

  /** Drops the masked address and the params of every delivery of the recipient. */
  int anonymiseForRecipient(UserAccountId recipient);
}
