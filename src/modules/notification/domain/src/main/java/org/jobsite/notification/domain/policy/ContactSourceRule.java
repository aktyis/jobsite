package org.jobsite.notification.domain.policy;

import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.NotificationType;

/** Where the address of a type comes from. */
public final class ContactSourceRule {

  private ContactSourceRule() {}

  public static ContactSource source(NotificationType type) {
    return type == NotificationType.ACCOUNT_DELETION_CONFIRMATION
            || type == NotificationType.ACCOUNT_DELETION_COMPLETED
        ? ContactSource.DELETION_SNAPSHOT
        : ContactSource.LOOKUP;
  }
}
