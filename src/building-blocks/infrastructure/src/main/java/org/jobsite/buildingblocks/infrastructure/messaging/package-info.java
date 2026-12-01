/**
 * Commands, queries and integration events in production (Foundations §5.5–§5.8, §6.1–§6.3): {@link
 * org.jobsite.buildingblocks.infrastructure.messaging.TransactionalCommandBus}, {@link
 * org.jobsite.buildingblocks.infrastructure.messaging.TransactionalQueryBus}, the transactional
 * outbox ({@link org.jobsite.buildingblocks.infrastructure.messaging.OutboxEventPublisher}, {@link
 * org.jobsite.buildingblocks.infrastructure.messaging.JdbcOutboxStore}, {@link
 * org.jobsite.buildingblocks.infrastructure.messaging.OutboxRelay}), the in-process transport and
 * the inbox ({@link org.jobsite.buildingblocks.infrastructure.messaging.JdbcInboxStore}, {@link
 * org.jobsite.buildingblocks.infrastructure.messaging.InboxProcessor}).
 */
package org.jobsite.buildingblocks.infrastructure.messaging;
