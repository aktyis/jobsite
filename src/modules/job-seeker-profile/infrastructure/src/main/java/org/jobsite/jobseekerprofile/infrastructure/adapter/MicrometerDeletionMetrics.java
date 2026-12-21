package org.jobsite.jobseekerprofile.infrastructure.adapter;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.jobsite.jobseekerprofile.application.process.DeletionMetrics;

/** Gauge {@code jobsite.account_deletion.stalled} and counter {@code ….escalations} (plan S8). */
public final class MicrometerDeletionMetrics implements DeletionMetrics {

  private final AtomicLong stalled = new AtomicLong();
  private final Counter escalations;

  public MicrometerDeletionMetrics(MeterRegistry registry) {
    if (registry == null) {
      escalations = null;
      return;
    }
    Gauge.builder("jobsite.account_deletion.stalled", stalled, AtomicLong::get)
        .description("AccountDeletion processes currently STALLED")
        .register(registry);
    escalations =
        Counter.builder("jobsite.account_deletion.escalations")
            .description("AccountDeletion escalations at requestedAt + 7 days")
            .register(registry);
  }

  @Override
  public void recordStalledProcesses(long count) {
    stalled.set(count);
  }

  @Override
  public void recordEscalation() {
    if (escalations != null) {
      escalations.increment();
    }
  }
}
