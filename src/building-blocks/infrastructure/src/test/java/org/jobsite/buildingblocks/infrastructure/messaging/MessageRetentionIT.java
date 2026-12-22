package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.infrastructure.ModuleFlywayMigrator;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Payload retention against PostgreSQL (questions.md P3-OUTBOX-PII): PUBLISHED outbox rows older
 * than {@code outbox-days} are deleted, PENDING (new or failing) rows never; payloads of PROCESSED
 * and REJECTED inbox rows older than {@code inbox-payload-days} are scrubbed while the row and its
 * dedupe key stay; RECEIVED, FAILED and DEAD rows keep their payload.
 */
class MessageRetentionIT {

  private static final ModuleId ALPHA = new ModuleId("payload-alpha");
  private static final ModuleId BETA = new ModuleId("payload-beta");
  private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
  private static final String PII = "{\"reason\": \"personal text\"}";
  private static final String REJECTED_ERROR = "SEEKER_NOT_ELIGIBLE: Jane Roe, born 1990, refused";
  private static final String FAILURE_ERROR = "IllegalStateException: Jane Roe not found";

  @IntegrationEventType(name = "Pinged", version = 1, aggregateType = "Ping")
  record Pinged(String aggregateId) implements IntegrationEvent {}

  private static DataSource dataSource;
  private static JdbcClient jdbc;
  private static JdbcOutboxStore outbox;
  private static JdbcInboxStore inbox;

  private MutableClock clock;

  @BeforeAll
  static void migrate() {
    PostgresTestContainer.POSTGRES.start();
    dataSource =
        new DriverManagerDataSource(
            PostgresTestContainer.POSTGRES.getJdbcUrl(),
            PostgresTestContainer.POSTGRES.getUsername(),
            PostgresTestContainer.POSTGRES.getPassword());
    new ModuleFlywayMigrator(
            dataSource, List.of(ModuleDescriptor.of(ALPHA), ModuleDescriptor.of(BETA)))
        .migrate();
    jdbc = JdbcClient.create(dataSource);
    HandlerRegistryProvider noHandlers =
        new HandlerRegistryProvider(
            new StaticListableBeanFactory()
                .getBeanProvider(org.jobsite.buildingblocks.application.HandlerSet.class),
            java.util.Set::of);
    KernelSubscriptionRegistry subscriptions = new KernelSubscriptionRegistry(noHandlers);
    outbox =
        new JdbcOutboxStore(
            dataSource, new JacksonEventSerializer(), subscriptions, java.time.Clock.systemUTC());
    inbox =
        new JdbcInboxStore(
            dataSource,
            new JacksonEventSerializer(),
            (type, version) -> Pinged.class,
            java.time.Clock.systemUTC());
  }

  @BeforeEach
  void clean() {
    for (ModuleId m : List.of(ALPHA, BETA)) {
      jdbc.sql("DELETE FROM " + m.schema() + ".outbox").update();
      jdbc.sql("DELETE FROM " + m.schema() + ".inbox").update();
    }
    clock = new MutableClock(NOW);
  }

  // ---------------------------------------------------------------- outbox

  @Test
  @DisplayName(
      "PUBLISHED outbox rows older than 14 days are deleted; younger ones and PENDING (new or failing) rows stay")
  void outboxOnlyOldPublished() {
    Instant old = NOW.minus(Duration.ofDays(15));
    Instant young = NOW.minus(Duration.ofDays(13));
    outboxRow(ALPHA, "published-old", "PUBLISHED", old, 1);
    outboxRow(ALPHA, "published-young", "PUBLISHED", young, 1);
    outboxRow(ALPHA, "pending-old", "PENDING", null, 0);
    outboxRow(ALPHA, "failing-old", "PENDING", null, 7);
    outboxRow(BETA, "published-old", "PUBLISHED", old, 1);

    long affected = job(MessageRetentionProperties.defaults()).runOnce();

    assertThat(affected).isEqualTo(2);
    assertThat(outboxIds(ALPHA))
        .containsExactlyInAnyOrder("published-young", "pending-old", "failing-old");
    assertThat(outboxIds(BETA)).isEmpty();
  }

  @Test
  @DisplayName("the outbox cutoff is exclusive and follows outbox-days and the business clock")
  void outboxCutoff() {
    outboxRow(ALPHA, "exactly-3-days", "PUBLISHED", NOW.minus(Duration.ofDays(3)), 1);
    MessageRetentionJob job = job(new MessageRetentionProperties(3, null, null, null));

    assertThat(job.runOnce()).isZero();
    assertThat(outboxIds(ALPHA)).containsExactly("exactly-3-days");

    clock.advance(Duration.ofMillis(1));
    assertThat(job.runOnce()).isEqualTo(1);
    assertThat(outboxIds(ALPHA)).isEmpty();
  }

  @Test
  @DisplayName("outbox rows are deleted in batches until none is expired; a rerun deletes nothing")
  void outboxBatches() {
    for (int i = 0; i < 7; i++) {
      outboxRow(ALPHA, "old-" + i, "PUBLISHED", NOW.minus(Duration.ofDays(20)), 1);
    }

    assertThat(outbox.deletePublishedBefore(ALPHA, NOW.minus(Duration.ofDays(14)), 3)).isEqualTo(3);
    MessageRetentionJob job = job(new MessageRetentionProperties(null, null, null, 3));
    assertThat(job.runOnce()).isEqualTo(4);
    assertThat(job.runOnce()).isZero();
    assertThat(outboxIds(ALPHA)).isEmpty();
  }

  @Test
  @DisplayName(
      "two instances running at once delete every expired row exactly once (SKIP LOCKED), without errors")
  void concurrentInstances() throws Exception {
    for (int i = 0; i < 200; i++) {
      outboxRow(ALPHA, "old-" + i, "PUBLISHED", NOW.minus(Duration.ofDays(20)), 1);
    }
    outboxRow(ALPHA, "pending", "PENDING", null, 3);
    MessageRetentionProperties small = new MessageRetentionProperties(null, null, null, 5);
    MessageRetentionJob first = job(small);
    MessageRetentionJob second = job(small);
    CyclicBarrier start = new CyclicBarrier(2);

    CompletableFuture<Long> a = CompletableFuture.supplyAsync(() -> runAfter(start, first));
    CompletableFuture<Long> b = CompletableFuture.supplyAsync(() -> runAfter(start, second));

    assertThat(a.get() + b.get()).isEqualTo(200);
    assertThat(outboxIds(ALPHA)).containsExactly("pending");
  }

  // ---------------------------------------------------------------- inbox

  @Test
  @DisplayName(
      "payloads of PROCESSED and REJECTED inbox rows older than 14 days are scrubbed; rows stay; RECEIVED, FAILED, DEAD and young rows keep theirs")
  void inboxScrub() {
    Instant old = NOW.minus(Duration.ofDays(15));
    Instant young = NOW.minus(Duration.ofDays(13));
    inboxRow(ALPHA, "processed-old", "PROCESSED", old);
    inboxRow(ALPHA, "rejected-old", "REJECTED", old);
    inboxRow(ALPHA, "processed-young", "PROCESSED", young);
    inboxRow(ALPHA, "rejected-young", "REJECTED", young);
    inboxRow(ALPHA, "failed", "FAILED", null);
    inboxRow(ALPHA, "dead", "DEAD", null);
    inboxRow(ALPHA, "received", "RECEIVED", null);
    inboxRow(BETA, "rejected-old", "REJECTED", old);

    long affected = job(MessageRetentionProperties.defaults()).runOnce();

    assertThat(affected).isEqualTo(3);
    Map<String, Map<String, Object>> rows = inboxRows(ALPHA);
    assertThat(rows).hasSize(7);
    for (String scrubbed : List.of("processed-old", "rejected-old")) {
      assertThat(rows.get(scrubbed).get("payload")).isEqualTo("{}");
      assertThat(rows.get(scrubbed).get("scrubbed")).isEqualTo(NOW.atOffset(ZoneOffset.UTC));
    }
    for (String kept : List.of("processed-young", "rejected-young", "failed", "dead", "received")) {
      assertThat(rows.get(kept).get("payload")).as(kept).isEqualTo(PII.replace(" ", "").trim());
      assertThat(rows.get(kept).get("scrubbed")).as(kept).isNull();
    }
    // S2: the REJECTED error text is cut down to the code; other error texts are untouched
    assertThat(rows.get("rejected-old").get("error")).isEqualTo("SEEKER_NOT_ELIGIBLE");
    assertThat(rows.get("processed-old").get("error")).isNull();
    assertThat(rows.get("rejected-young").get("error")).isEqualTo(REJECTED_ERROR);
    assertThat(rows.get("failed").get("error")).isEqualTo(FAILURE_ERROR);
    assertThat(rows.get("dead").get("error")).isEqualTo(FAILURE_ERROR);
    assertThat(inboxRows(BETA).get("rejected-old").get("payload")).isEqualTo("{}");
    assertThat(inboxRows(BETA).get("rejected-old").get("error")).isEqualTo("SEEKER_NOT_ELIGIBLE");
    assertThat(job(MessageRetentionProperties.defaults()).runOnce()).as("rerun").isZero();
  }

  @Test
  @DisplayName("inbox payloads are scrubbed at most batch-size rows per statement")
  void inboxBatches() {
    for (int i = 0; i < 5; i++) {
      inboxRow(ALPHA, "old-" + i, "PROCESSED", NOW.minus(Duration.ofDays(20)));
    }

    assertThat(inbox.scrubPayloadsBefore(ALPHA, NOW.minus(Duration.ofDays(14)), NOW, 2))
        .isEqualTo(2);
    assertThat(job(new MessageRetentionProperties(null, null, null, 2)).runOnce()).isEqualTo(3);
    assertThat(inboxRows(ALPHA).values()).allMatch(r -> "{}".equals(r.get("payload")));
  }

  @Test
  @DisplayName("a scrubbed row still dedupes a redelivered event (K-60)")
  void scrubbedRowStillDedupes() {
    UUID eventId = UUID.randomUUID();
    OutboxRecord record =
        new OutboxRecord(
            1,
            new EventEnvelope<>(
                eventId,
                "Pinged",
                1,
                NOW.minus(Duration.ofDays(20)),
                "Ping",
                "p-1",
                UUID.randomUUID(),
                null,
                new Pinged("p-1")),
            0);
    assertThat(inbox.receive(ALPHA, "payload-alpha.Handler", BETA, record)).isTrue();
    inbox.markProcessed(ALPHA, eventId, "payload-alpha.Handler", NOW.minus(Duration.ofDays(20)));

    assertThat(job(MessageRetentionProperties.defaults()).runOnce()).isEqualTo(1);

    assertThat(inbox.receive(ALPHA, "payload-alpha.Handler", BETA, record)).isFalse();
    assertThat(inboxRows(ALPHA).get("payload-alpha.Handler").get("payload")).isEqualTo("{}");
  }

  @Test
  @DisplayName("S2: a row rejected through the store keeps only the error code after the scrub")
  void rejectedThroughStoreKeepsCode() {
    UUID eventId = UUID.randomUUID();
    OutboxRecord record =
        new OutboxRecord(
            2,
            new EventEnvelope<>(
                eventId,
                "Pinged",
                1,
                NOW.minus(Duration.ofDays(20)),
                "Ping",
                "p-2",
                UUID.randomUUID(),
                null,
                new Pinged("p-2")),
            0);
    inbox.receive(ALPHA, "payload-alpha.Rejecter", BETA, record);
    inbox.markRejected(
        ALPHA,
        eventId,
        "payload-alpha.Rejecter",
        Error.conflict("SEEKER_NOT_ELIGIBLE", "Jane Roe: salary 900 too low"),
        NOW.minus(Duration.ofDays(20)));
    assertThat(inboxRows(ALPHA).get("payload-alpha.Rejecter").get("error"))
        .isEqualTo("SEEKER_NOT_ELIGIBLE: Jane Roe: salary 900 too low");

    assertThat(job(MessageRetentionProperties.defaults()).runOnce()).isEqualTo(1);

    assertThat(inboxRows(ALPHA).get("payload-alpha.Rejecter"))
        .containsEntry("error", "SEEKER_NOT_ELIGIBLE")
        .containsEntry("payload", "{}");
  }

  @Test
  @DisplayName("the inbox cutoff follows inbox-payload-days independently of outbox-days")
  void inboxDaysIndependent() {
    inboxRow(ALPHA, "processed-5-days", "PROCESSED", NOW.minus(Duration.ofDays(5)));
    outboxRow(ALPHA, "published-5-days", "PUBLISHED", NOW.minus(Duration.ofDays(5)), 1);

    assertThat(job(new MessageRetentionProperties(30, 4, null, null)).runOnce()).isEqualTo(1);
    assertThat(inboxRows(ALPHA).get("processed-5-days").get("payload")).isEqualTo("{}");
    assertThat(outboxIds(ALPHA)).containsExactly("published-5-days");
  }

  @Test
  @DisplayName("store methods reject a limit below 1 and null instants")
  void storeValidation() {
    assertThatThrownBy(() -> outbox.deletePublishedBefore(ALPHA, NOW, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> outbox.deletePublishedBefore(ALPHA, null, 1))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> inbox.scrubPayloadsBefore(ALPHA, NOW, NOW, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> inbox.scrubPayloadsBefore(ALPHA, null, NOW, 1))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> inbox.scrubPayloadsBefore(ALPHA, NOW, null, 1))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("the scheduled job runs after start and stops cleanly")
  void scheduled() {
    outboxRow(ALPHA, "old", "PUBLISHED", NOW.minus(Duration.ofDays(20)), 1);
    MessageRetentionJob job =
        job(new MessageRetentionProperties(null, null, Duration.ofMillis(50), null));
    assertThat(job.isRunning()).isFalse();
    job.start();
    job.start(); // idempotent
    try {
      assertThat(job.isRunning()).isTrue();
      await().atMost(Duration.ofSeconds(10)).until(() -> outboxIds(ALPHA).isEmpty());
    } finally {
      job.stop();
    }
    assertThat(job.isRunning()).isFalse();
    job.stop(); // idempotent
  }

  // ---------------------------------------------------------------- helpers

  private MessageRetentionJob job(MessageRetentionProperties properties) {
    return new MessageRetentionJob(
        List.of(ALPHA, BETA), outbox, inbox, clock, properties, RoundLimiter.forPool(10, null));
  }

  private static long runAfter(CyclicBarrier barrier, MessageRetentionJob job) {
    try {
      barrier.await();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
    return job.runOnce();
  }

  private static void outboxRow(
      ModuleId module, String aggregateId, String status, Instant publishedAt, int attempts) {
    jdbc.sql(
            "INSERT INTO "
                + module.schema()
                + ".outbox (event_id, event_type, event_version, aggregate_type, aggregate_id,"
                + " occurred_at, correlation_id, payload, status, attempts, last_error,"
                + " published_at) VALUES (:id, 'Pinged', 1, 'Ping', :agg, :at, :corr,"
                + " CAST(:payload AS jsonb), :status, :attempts, :error, :publishedAt)")
        .param("id", UUID.randomUUID())
        .param("agg", aggregateId)
        .param("at", NOW.minus(Duration.ofDays(60)).atOffset(ZoneOffset.UTC))
        .param("corr", UUID.randomUUID())
        .param("payload", PII)
        .param("status", status)
        .param("attempts", attempts)
        .param("error", attempts > 1 ? "boom" : null, Types.VARCHAR)
        .param(
            "publishedAt",
            publishedAt == null ? null : publishedAt.atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE)
        .update();
  }

  private static List<String> outboxIds(ModuleId module) {
    return jdbc.sql("SELECT aggregate_id FROM " + module.schema() + ".outbox")
        .query(String.class)
        .list();
  }

  private static void inboxRow(
      ModuleId module, String handler, String status, Instant processedAt) {
    jdbc.sql(
            "INSERT INTO "
                + module.schema()
                + ".inbox (event_id, handler_name, source_module, source_position, event_type,"
                + " event_version, aggregate_type, aggregate_id, occurred_at, correlation_id,"
                + " payload, status, attempts, received_at, processed_at, last_error) VALUES (:id,"
                + " :handler, 'source', 1, 'Pinged', 1, 'Ping', 'a', :at, :corr,"
                + " CAST(:payload AS jsonb), :status, 1, :at, :processedAt, :error)")
        .param("id", UUID.randomUUID())
        .param("handler", handler)
        .param("at", NOW.minus(Duration.ofDays(60)).atOffset(ZoneOffset.UTC))
        .param("corr", UUID.randomUUID())
        .param("payload", PII)
        .param("status", status)
        .param(
            "processedAt",
            processedAt == null ? null : processedAt.atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE)
        .param("error", errorOf(status), Types.VARCHAR)
        .update();
  }

  /** What the inbox store writes as {@code last_error} for each status. */
  private static String errorOf(String status) {
    return switch (status) {
      case "REJECTED" -> REJECTED_ERROR;
      case "FAILED", "DEAD" -> FAILURE_ERROR;
      default -> null;
    };
  }

  /** handler name -> payload (text, normalised by jsonb) and payload_scrubbed_at. */
  private static Map<String, Map<String, Object>> inboxRows(ModuleId module) {
    Map<String, Map<String, Object>> rows = new java.util.LinkedHashMap<>();
    jdbc.sql(
            "SELECT handler_name, replace(payload::text, ' ', '') AS payload,"
                + " payload_scrubbed_at AS scrubbed, last_error FROM "
                + module.schema()
                + ".inbox")
        .query(rs -> {
          Map<String, Object> row = new java.util.HashMap<>();
          row.put("payload", rs.getString("payload"));
          row.put("error", rs.getString("last_error"));
          row.put("scrubbed", rs.getObject("scrubbed", java.time.OffsetDateTime.class));
          rows.put(rs.getString("handler_name"), row);
        });
    return rows;
  }
}
