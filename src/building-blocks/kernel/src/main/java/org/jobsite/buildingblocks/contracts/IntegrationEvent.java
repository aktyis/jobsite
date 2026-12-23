package org.jobsite.buildingblocks.contracts;

/**
 * An event published to other modules (Foundations §3.8, §5.4): a {@code record} in {@code
 * <module>.contracts.events}, annotated {@link IntegrationEventType} (ArchUnit R14, R16). Payload =
 * IDs and minimum fields only; no personal data (R18) and no free text from user documents.
 */
public interface IntegrationEvent {

  /** Partition / ordering key: a UUID string, or a composite {@code "a:b"} (e.g. Match). */
  String aggregateId();
}
