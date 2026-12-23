package org.jobsite.identityaccess.infrastructure.messaging;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.jobsite.identityaccess.domain.model.SecuritySettings;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.jobsite.identityaccess.infrastructure.persistence.AccessLogPartitionMaintainer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Daily access log retention (P3-BC01-B2, INV-BC01-13): at startup and every day (UTC) it creates
 * the monthly partitions ahead and drops the monthly partitions wholly older than {@code
 * identity-access.access-log-retention-days} (default 365, 30..3650, updatable by #39). Failures
 * are logged at ERROR; rows in the DEFAULT partition are reported at WARN.
 */
public class AccessLogRetentionScheduler {

  private static final Logger LOG = LoggerFactory.getLogger(AccessLogRetentionScheduler.class);

  private final AccessLogPartitionMaintainer maintainer;
  private final SecuritySettingRepository settings;

  public AccessLogRetentionScheduler(
      AccessLogPartitionMaintainer maintainer, SecuritySettingRepository settings) {
    this.maintainer = Objects.requireNonNull(maintainer, "maintainer");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  /** One run; returns the dropped partitions. */
  @Scheduled(
      cron = "${jobsite.identity-access.access-log-retention-cron:0 15 2 * * *}",
      zone = "UTC")
  public List<String> run() {
    try {
      maintainer.ensurePartitions();
    } catch (RuntimeException e) {
      LOG.error("access log partition creation failed", e);
    }
    List<String> dropped = List.of();
    try {
      Duration retention = SecuritySettings.from(settings.findAll()).accessLogRetention();
      dropped = maintainer.dropExpired(retention);
    } catch (RuntimeException e) {
      LOG.error("access log retention failed", e);
    }
    try {
      long rows = maintainer.defaultPartitionRows();
      if (rows > 0) {
        LOG.warn(
            "{} access log rows sit in the DEFAULT partition; retention never drops them", rows);
      }
    } catch (RuntimeException e) {
      LOG.error("access log DEFAULT partition check failed", e);
    }
    return dropped;
  }
}
