package org.jobsite.notification.domain.policy;

import java.util.Optional;
import org.jobsite.notification.domain.model.ChannelRow;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.TypePreference;

/** Immediate email or digest. */
public final class EmailFrequencyRule {

  private EmailFrequencyRule() {}

  /**
   * SAVED_SEARCH_ALERT follows the payload; mandatory types and the deletion types are immediate;
   * otherwise the user's choice, then the default of the row.
   */
  public static EmailFrequency frequency(
      NotificationType type,
      ChannelRow row,
      Optional<TypePreference> preference,
      Optional<String> payloadDelivery) {
    if (row.mandatory()
        || type == NotificationType.ACCOUNT_DELETION_CONFIRMATION
        || type == NotificationType.ACCOUNT_DELETION_COMPLETED) {
      return EmailFrequency.IMMEDIATE;
    }
    if (type == NotificationType.SAVED_SEARCH_ALERT && payloadDelivery.isPresent()) {
      return "DIGEST".equals(payloadDelivery.get())
          ? EmailFrequency.DIGEST
          : EmailFrequency.IMMEDIATE;
    }
    return preference.map(TypePreference::emailFrequency).orElse(row.defaultEmailFrequency());
  }
}
