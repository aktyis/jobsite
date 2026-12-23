package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** An employer waiting for manual verification. */
public record VerificationQueueEntry(
    EmployerId employerId,
    String reason,
    QueueState state,
    Instant enqueuedAt,
    AdminId lastOfficerId,
    Instant lastActionAt,
    Instant slaWarnedAt) {

  public VerificationQueueEntry {
    Objects.requireNonNull(employerId, "employerId");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(enqueuedAt, "enqueuedAt");
  }

  /** A new waiting entry. */
  public static VerificationQueueEntry pending(EmployerId employer, String reason, Instant at) {
    return new VerificationQueueEntry(employer, reason, QueueState.PENDING, at, null, null, null);
  }

  /** The officer marked the employer contacted. */
  public VerificationQueueEntry contacted(AdminId officer, Instant at) {
    return new VerificationQueueEntry(
        employerId, reason, QueueState.CONTACTED, enqueuedAt, officer, at, slaWarnedAt);
  }

  /** The case went back to manual review: pending again, keeps its place. */
  public VerificationQueueEntry backToPending() {
    return new VerificationQueueEntry(
        employerId, reason, QueueState.PENDING, enqueuedAt, null, null, slaWarnedAt);
  }
}
