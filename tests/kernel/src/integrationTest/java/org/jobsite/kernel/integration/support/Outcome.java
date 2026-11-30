package org.jobsite.kernel.integration.support;

/** Scripted outcome of one fixture event-handler invocation (Foundations §6.3 item 6). */
public enum Outcome {
  /** {@code Result.success()} → PROCESSED. */
  SUCCEED,
  /** {@code Failure} of kind UNAVAILABLE → FAILED, retried, blocks later events. */
  UNAVAILABLE,
  /** {@code Failure} of kind VALIDATION (business rejection) → REJECTED, not retried. */
  REJECT,
  /** Exception → FAILED, retried, blocks later events. */
  THROW
}
