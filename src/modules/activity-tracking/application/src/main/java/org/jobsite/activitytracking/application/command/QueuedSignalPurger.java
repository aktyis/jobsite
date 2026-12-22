package org.jobsite.activitytracking.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Removes the seeker's queued {@code BehaviorSignalRecorded} (#37) events from the module's outbox,
 * so a seeker purge leaves no behaviour data behind (T-BC10-A08, Saga_Catalog end state). Called
 * inside the purge transaction, under the seeker advisory lock. Abstract on purpose: an adapter
 * must say what it does; {@link #noQueue()} is for event publishers without a queue.
 */
public interface QueuedSignalPurger {

  /**
   * @return the number of queued signal events removed
   */
  int deleteQueuedSignalsOf(JobSeekerId seeker);

  /** For in-memory publishers that keep no queue (acceptance harness): nothing is ever queued. */
  static QueuedSignalPurger noQueue() {
    return seeker -> 0;
  }
}
