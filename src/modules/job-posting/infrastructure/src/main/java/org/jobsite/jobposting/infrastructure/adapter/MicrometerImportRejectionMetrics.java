package org.jobsite.jobposting.infrastructure.adapter;

import io.micrometer.core.instrument.MeterRegistry;
import org.jobsite.jobposting.application.subscriber.ImportRejectionMetrics;

/** Counter {@code jobposting_partner_import_rejected_total{code}} (G-XQ-41). */
public final class MicrometerImportRejectionMetrics implements ImportRejectionMetrics {

  private final MeterRegistry registry;

  public MicrometerImportRejectionMetrics(MeterRegistry registry) {
    this.registry = registry;
  }

  @Override
  public void recordRejected(String code) {
    if (registry != null) {
      registry.counter("jobposting_partner_import_rejected_total", "code", code).increment();
    }
  }
}
