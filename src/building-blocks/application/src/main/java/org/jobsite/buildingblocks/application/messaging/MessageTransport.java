package org.jobsite.buildingblocks.application.messaging;

import org.jobsite.buildingblocks.application.ModuleId;

/**
 * Broker seam (Foundations §6.2 item 5). In process: fans the record out to the subscriber inboxes.
 * A Kafka/RabbitMQ transport (partition key = aggregateId) replaces it without module changes.
 */
public interface MessageTransport {

  /**
   * Delivers one outbox record of the source module.
   *
   * @throws RuntimeException if any subscriber could not receive it (the relay retries)
   */
  void deliver(ModuleId source, OutboxRecord record);
}
