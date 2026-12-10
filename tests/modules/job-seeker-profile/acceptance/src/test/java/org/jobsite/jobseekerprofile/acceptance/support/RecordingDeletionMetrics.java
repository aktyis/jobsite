package org.jobsite.jobseekerprofile.acceptance.support;

import org.jobsite.jobseekerprofile.application.process.DeletionMetrics;

/**
 * Records the AccountDeletion metrics (plan rule 2: application port; Micrometer adapter in
 * infrastructure): the last value of the gauge {@code jobseeker.account_deletion.stalled} and the
 * counter {@code jobseeker.account_deletion.escalated}.
 */
public final class RecordingDeletionMetrics implements DeletionMetrics {

  private long stalled = -1;
  private int escalated;

  @Override
  public synchronized void recordStalledProcesses(long count) {
    this.stalled = count;
  }

  @Override
  public synchronized void recordEscalation() {
    escalated++;
  }

  /** Last gauge value; -1 if never set. */
  public synchronized long stalledGauge() {
    return stalled;
  }

  public synchronized int escalatedCounter() {
    return escalated;
  }
}
