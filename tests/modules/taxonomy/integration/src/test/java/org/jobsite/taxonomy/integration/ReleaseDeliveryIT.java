package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.integration.support.ProbeConsumerModule;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Slice S3 — delivery of #36 through outbox → relay → inbox of a test consumer (Foundations §6.2,
 * §6.3; AC-15).
 */
class ReleaseDeliveryIT extends TaxonomyIntegrationTest {

  private static final ModuleId TAXONOMY = new ModuleId("taxonomy");

  @Autowired MessageTransport transport;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private List<Map<String, Object>> received(UUID eventId) {
    return jdbc.sql("SELECT * FROM " + ProbeConsumerModule.SCHEMA + ".received WHERE event_id = :e")
        .param("e", eventId)
        .query()
        .listOfRows();
  }

  private List<UUID> receivedOrder(List<UUID> eventIds) {
    return jdbc.sql(
            "SELECT event_id FROM "
                + ProbeConsumerModule.SCHEMA
                + ".received WHERE event_id IN (:ids) ORDER BY seq")
        .param("ids", eventIds)
        .query(UUID.class)
        .list();
  }

  private List<Map<String, Object>> outboxRows(long highWater) {
    return jdbc.sql(
            "SELECT * FROM taxonomy.outbox WHERE position > :p AND event_type = 'TaxonomyUpdated'"
                + " ORDER BY position")
        .param("p", highWater)
        .query()
        .listOfRows();
  }

  @Test
  @DisplayName(
      "T-BC02-I10 AC-BC02-15 releases published back-to-back share aggregateId \"taxonomy\" and reach a consumer in version order")
  void releasesDeliveredInOrder() {
    long highWater = outboxHighWater();

    TaxonomyVersion first = givenReleaseWithSkill("I10-A");
    TaxonomyVersion second = givenReleaseWithSkill("I10-B");

    List<Map<String, Object>> rows = outboxRows(highWater);
    assertThat(rows).hasSize(2);
    assertThat(rows).allSatisfy(r -> assertThat(r.get("aggregate_id")).isEqualTo("taxonomy"));
    List<UUID> eventIds = rows.stream().map(r -> (UUID) r.get("event_id")).toList();
    await(Duration.ofSeconds(15)).until(() -> receivedOrder(eventIds).size() == 2);
    assertThat(receivedOrder(eventIds)).containsExactlyElementsOf(eventIds);
    assertThat(
            jdbc.sql(
                    "SELECT taxonomy_version FROM "
                        + ProbeConsumerModule.SCHEMA
                        + ".received WHERE event_id IN (:ids) ORDER BY seq")
                .param("ids", eventIds)
                .query(Long.class)
                .list())
        .containsExactly(first.value(), second.value());
    assertThat(
            jdbc.sql(
                    "SELECT DISTINCT aggregate_id FROM "
                        + ProbeConsumerModule.SCHEMA
                        + ".received WHERE event_id IN (:ids)")
                .param("ids", eventIds)
                .query(String.class)
                .list())
        .containsExactly("taxonomy");
  }

  @Test
  @DisplayName(
      "AC-BC02-15 Foundations §10.5 inbox dedupe: delivering the same #36 outbox record again has one effect at the consumer")
  void duplicateDeliveryHandledOnce() {
    long highWater = outboxHighWater();
    TaxonomyVersion version = givenReleaseWithSkill("I10-DUP");
    Map<String, Object> row = outboxRows(highWater).get(0);
    UUID eventId = (UUID) row.get("event_id");
    await(Duration.ofSeconds(15)).until(() -> received(eventId).size() == 1);

    EventEnvelope<TaxonomyUpdated> envelope =
        new EventEnvelope<>(
            eventId,
            (String) row.get("event_type"),
            ((Number) row.get("event_version")).intValue(),
            toInstant(row.get("occurred_at")),
            (String) row.get("aggregate_type"),
            (String) row.get("aggregate_id"),
            (UUID) row.get("correlation_id"),
            (UUID) row.get("causation_id"),
            new TaxonomyUpdated(
                version,
                List.of(new TaxonomyChange(TaxonomyItemType.SKILL, "I10-DUP", ChangeType.ADDED))));
    transport.deliver(
        TAXONOMY,
        new OutboxRecord(
            ((Number) row.get("position")).longValue(),
            envelope,
            ((Number) row.get("attempts")).intValue()));

    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(3))
        .until(() -> received(eventId).size() == 1);
    assertThat(
            count(
                "SELECT count(*) FROM "
                    + ProbeConsumerModule.SCHEMA
                    + ".inbox WHERE event_id = ? AND handler_name = ?",
                eventId,
                ProbeConsumerModule.HANDLER))
        .isOne();
  }

  private static Instant toInstant(Object timestamp) {
    if (timestamp instanceof Timestamp ts) {
      return ts.toInstant();
    }
    if (timestamp instanceof OffsetDateTime odt) {
      return odt.toInstant();
    }
    throw new AssertionError("unexpected timestamptz value " + timestamp);
  }
}
