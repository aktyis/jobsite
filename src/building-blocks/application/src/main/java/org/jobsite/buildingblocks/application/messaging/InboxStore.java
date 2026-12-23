package org.jobsite.buildingblocks.application.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.domain.Error;

/** The module inboxes (Foundations §5.7, §6.3). */
public interface InboxStore {

  /**
   * Stores the record for one subscribing handler in the current transaction.
   *
   * @return {@code false} if the inbox already has {@code (eventId, handlerName)} (dedupe, K-60)
   */
  boolean receive(ModuleId subscriber, String handlerName, ModuleId source, OutboxRecord record);

  /**
   * Rows ready for handling: RECEIVED, or FAILED with {@code next_attempt_at <= now}, and no
   * earlier row of the same (handler, source, aggregate) RECEIVED, FAILED or DEAD (§6.3 item 5).
   */
  List<InboxRecord> fetchReady(ModuleId subscriber, int limit, Instant now);

  /** Handled successfully. */
  void markProcessed(ModuleId subscriber, UUID eventId, String handlerName, Instant at);

  /** Business rejection; the error code is stored in {@code last_error}. */
  void markRejected(ModuleId subscriber, UUID eventId, String handlerName, Error error, Instant at);

  /** Failed attempt; retry not before {@code nextAttemptAt}. */
  void markFailed(
      ModuleId subscriber, UUID eventId, String handlerName, String error, Instant nextAttemptAt);

  /** Failed for the last allowed time; parked until replayed. */
  void markDead(ModuleId subscriber, UUID eventId, String handlerName, String error, Instant at);
}
