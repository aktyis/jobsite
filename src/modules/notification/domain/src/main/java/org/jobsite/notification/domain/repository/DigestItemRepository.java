package org.jobsite.notification.domain.repository;

import java.util.Collection;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DigestItem;

/** Items waiting for a digest email. */
public interface DigestItemRepository {

  /** False when an item of the same (source event, recipient, type) exists. */
  boolean insertIfAbsent(DigestItem item);

  List<DigestItem> findUndigested(UserAccountId recipient);

  void saveAll(Collection<DigestItem> items);

  /** Recipients that have undigested items, at most {@code limit}. */
  List<UserAccountId> claimPendingRecipients(int limit);

  int deleteByRecipient(UserAccountId recipient);

  /** The items that went into a digest delivery (empty when the store does not know). */
  default List<DigestItem> findByDigestDelivery(DeliveryId delivery) {
    return List.of();
  }
}
