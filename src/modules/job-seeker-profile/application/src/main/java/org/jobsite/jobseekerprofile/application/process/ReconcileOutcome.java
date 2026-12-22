package org.jobsite.jobseekerprofile.application.process;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;

/**
 * What one reconciler step changed for a process; empty when nothing was due.
 *
 * @param stalled the process went STALLED in this step
 * @param republished #8 was re-published in this step
 * @param escalated the process was escalated in this step
 * @param retryCount re-publishes so far
 * @param deadlineAt the ack deadline
 * @param legalDeadlineAt the legal deadline
 * @param missing contexts that have not acknowledged, in enum order (log format)
 */
public record ReconcileOutcome(
    boolean stalled,
    boolean republished,
    boolean escalated,
    int retryCount,
    Instant deadlineAt,
    Instant legalDeadlineAt,
    Set<DeletionContext> missing) {

  public ReconcileOutcome {
    missing =
        missing == null || missing.isEmpty()
            ? Collections.unmodifiableSet(EnumSet.noneOf(DeletionContext.class))
            : Collections.unmodifiableSet(EnumSet.copyOf(missing));
  }

  /** Nothing was due (or the process is unknown). */
  public static ReconcileOutcome none() {
    return new ReconcileOutcome(false, false, false, 0, null, null, Set.of());
  }

  /** Whether the step changed the process. */
  public boolean changed() {
    return stalled || republished || escalated;
  }
}
