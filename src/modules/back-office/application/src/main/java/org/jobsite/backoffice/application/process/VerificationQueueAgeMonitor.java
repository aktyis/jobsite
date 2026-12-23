package org.jobsite.backoffice.application.process;

import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.backoffice.domain.policy.VerificationSlaPolicy;
import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;

/**
 * INV-BC14-15: sets the gauge to the age of the oldest queued employer and logs one WARN per entry
 * once its SLA in working days is exceeded. It only observes: it never decides, audits or calls
 * BC-05.
 */
public final class VerificationQueueAgeMonitor {

  private static final System.Logger LOG =
      System.getLogger(VerificationQueueAgeMonitor.class.getName());

  private final VerificationQueueRepository queue;
  private final VerificationQueueMetrics metrics;
  private final Clock clock;
  private final int slaWorkingDays;

  public VerificationQueueAgeMonitor(
      VerificationQueueRepository queue,
      VerificationQueueMetrics metrics,
      Clock clock,
      int slaWorkingDays) {
    this.queue = queue;
    this.metrics = metrics;
    this.clock = clock;
    this.slaWorkingDays = slaWorkingDays;
  }

  public void run() {
    Instant now = clock.instant();
    long age =
        queue.oldest().map(e -> Duration.between(e.enqueuedAt(), now).toSeconds()).orElse(0L);
    metrics.recordOldestAgeSeconds(age);
    for (VerificationQueueEntry entry : queue.findUnwarned()) {
      if (!now.isBefore(VerificationSlaPolicy.deadline(entry.enqueuedAt(), slaWorkingDays))) {
        LOG.log(
            Level.WARNING,
            "VERIFICATION_SLA_EXCEEDED employer="
                + entry.employerId().value()
                + " enqueuedAt="
                + entry.enqueuedAt());
        queue.markWarned(entry.employerId(), now);
      }
    }
  }
}
