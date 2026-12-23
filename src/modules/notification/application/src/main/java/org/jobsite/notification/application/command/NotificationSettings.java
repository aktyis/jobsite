package org.jobsite.notification.application.command;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Tunables of the BC-15 application layer (package section 5.4, properties jobsite.notification.*).
 */
public record NotificationSettings(
    int maxPerUserPerDay,
    int retryMaxAttempts,
    int deletionSnapshotMaxDays,
    int deliveryBatch,
    Duration lease,
    int digestBatch,
    int maxDigestBatches,
    String smsSenderId,
    Language defaultLanguage) {

  public static final NotificationSettings DEFAULT =
      new NotificationSettings(
          20, 5, 30, 50, Duration.ofMinutes(15), 200, 50, "JobSite", Language.AR);

  public NotificationSettings {
    if (maxPerUserPerDay < 1 || retryMaxAttempts < 1 || deletionSnapshotMaxDays < 1) {
      throw new IllegalArgumentException("limits must be >= 1");
    }
    if (deliveryBatch < 1 || digestBatch < 1 || maxDigestBatches < 1) {
      throw new IllegalArgumentException("batch sizes must be >= 1");
    }
    if (lease == null || lease.isZero() || lease.isNegative()) {
      throw new IllegalArgumentException("lease must be positive");
    }
    if (defaultLanguage == null) {
      throw new IllegalArgumentException("defaultLanguage is required");
    }
  }
}
