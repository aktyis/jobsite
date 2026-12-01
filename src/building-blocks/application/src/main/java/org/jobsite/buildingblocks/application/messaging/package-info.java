/**
 * Outbox and inbox SPI (Foundations §5.7, §6.2, §6.3), implemented in
 * building-blocks-infrastructure ({@code JdbcOutboxStore}, {@code JdbcInboxStore}, {@code
 * InProcessMessageTransport}, ...). Module code never uses these types; it publishes through {@code
 * EventPublisher} and subscribes with {@code IntegrationEventHandler}. JDK only.
 */
package org.jobsite.buildingblocks.application.messaging;
