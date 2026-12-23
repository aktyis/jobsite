package org.jobsite.backoffice.application.process;

/** Gauge of the oldest queue entry's age; implemented by the infrastructure (Micrometer). */
public interface VerificationQueueMetrics {

  void recordOldestAgeSeconds(long seconds);
}
