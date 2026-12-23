package org.jobsite.backoffice.infrastructure.adapter;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.backoffice.application.process.VerificationQueueMetrics;

/** Gauge {@code back_office.verification_queue.oldest_age_seconds} (Q-SAGA-05, INV-BC14-15). */
public final class MicrometerVerificationQueueMetrics implements VerificationQueueMetrics {

  private final AtomicLong oldestAgeSeconds = new AtomicLong();

  /** {@code registry} may be null (no metrics in this context); the value is then only kept. */
  public MicrometerVerificationQueueMetrics(MeterRegistry registry) {
    if (registry != null) {
      Gauge.builder(
              "back_office.verification_queue.oldest_age_seconds",
              oldestAgeSeconds,
              AtomicLong::get)
          .description("Age of the oldest employer waiting for manual verification")
          .baseUnit("seconds")
          .register(registry);
    }
  }

  @Override
  public void recordOldestAgeSeconds(long seconds) {
    oldestAgeSeconds.set(seconds);
  }
}
