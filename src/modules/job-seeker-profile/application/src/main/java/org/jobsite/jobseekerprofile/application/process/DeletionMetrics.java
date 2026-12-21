package org.jobsite.jobseekerprofile.application.process;

/** Metrics of the AccountDeletion reconciler (plan S8). */
public interface DeletionMetrics {

  /** Gauge: processes currently STALLED. */
  void recordStalledProcesses(long count);

  /** Counter: one escalation. */
  void recordEscalation();
}
