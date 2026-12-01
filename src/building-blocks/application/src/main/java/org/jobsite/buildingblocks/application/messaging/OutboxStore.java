package org.jobsite.buildingblocks.application.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;

/** The module outboxes (Foundations §5.7, §6.2). */
public interface OutboxStore {

  /** Appends the envelope to the module's outbox inside the current transaction. */
  void append(ModuleId module, EventEnvelope<?> envelope);

  /**
   * Pending rows ready for delivery, ordered by position, locked for the current transaction (skip
   * rows locked by others). A row is not returned while an earlier pending row of the same
   * aggregate exists (order per aggregate, K-52).
   */
  List<OutboxRecord> fetchPending(ModuleId module, int limit);

  /** Marks the row delivered to every subscriber. */
  void markPublished(ModuleId module, UUID eventId, Instant at);

  /** Records a failed delivery: {@code attempts + 1}, retry not before {@code nextAttemptAt}. */
  void markFailed(ModuleId module, UUID eventId, String error, Instant nextAttemptAt);
}
