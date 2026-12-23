package org.jobsite.notification.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;

/** In-app items (write side). */
public interface InAppNotificationRepository {

  Optional<InAppNotification> findById(InAppNotificationId id);

  /** False when an item of the same (source event, recipient, type) exists. */
  boolean insertIfAbsent(InAppNotification item);

  void save(InAppNotification item);

  /** The recipient's unread, not deleted items. */
  List<InAppNotification> findUnreadByRecipient(UserAccountId recipient);

  int deleteByRecipient(UserAccountId recipient);
}
