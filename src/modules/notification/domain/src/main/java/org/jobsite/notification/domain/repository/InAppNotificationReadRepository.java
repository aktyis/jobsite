package org.jobsite.notification.domain.repository;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotification;

/** The notification center's read side: newest first, soft-deleted items hidden. */
public interface InAppNotificationReadRepository {

  List<InAppNotification> page(UserAccountId recipient, boolean unreadOnly, int page, int size);

  long count(UserAccountId recipient, boolean unreadOnly);
}
