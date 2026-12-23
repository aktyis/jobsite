package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.backoffice.application.process.VerificationQueueMetrics;

/**
 * Records the gauge {@code backoffice.verification_queue.oldest_age_seconds} (plan S3: an
 * application port, a Micrometer adapter in infrastructure, as BC-04 {@code DeletionMetrics}).
 */
public final class RecordingVerificationQueueMetrics implements VerificationQueueMetrics {

  private final List<Long> values = new ArrayList<>();

  @Override
  public synchronized void recordOldestAgeSeconds(long seconds) {
    values.add(seconds);
  }

  /** Every value set, in order. */
  public synchronized List<Long> values() {
    return List.copyOf(values);
  }

  /** The last value set; -1 if the gauge was never set. */
  public synchronized long last() {
    return values.isEmpty() ? -1 : values.get(values.size() - 1);
  }
}
