package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.infrastructure.ModuleDescriptor;
import org.jobsite.buildingblocks.infrastructure.ModuleFlywayMigrator;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.PostgresTestContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Inbox retention against PostgreSQL (questions.md §M G1-RET): PROCESSED rows older than {@code
 * kernel.inbox-retention-days} are deleted; FAILED, REJECTED, DEAD and RECEIVED rows are kept.
 */
class InboxRetentionIT {

  private static final ModuleId ALPHA = new ModuleId("retention-alpha");
  private static final ModuleId BETA = new ModuleId("retention-beta");
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private static DataSource dataSource;
  private static JdbcClient jdbc;
  private static JdbcInboxStore store;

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
    store =
        new JdbcInboxStore(
            dataSource,
            new JacksonEventSerializer(),
            (type, version) -> {
              throw new IllegalStateException("not used");
            },
            java.time.Clock.systemUTC());
  }

  @BeforeEach
  void clean() {
    jdbc.sql("DELETE FROM " + ALPHA.schema() + ".inbox").update();
    jdbc.sql("DELETE FROM " + BETA.schema() + ".inbox").update();
    clock = new MutableClock(NOW);
  }

  @Test
  @DisplayName(
      "PROCESSED rows older than 30 days are deleted; younger ones and other statuses stay")
  void deletesOnlyOldProcessedRows() {
    Instant old = NOW.minus(Duration.ofDays(31));
    Instant young = NOW.minus(Duration.ofDays(29));
    insert(ALPHA, "PROCESSED-old", "PROCESSED", old);
    insert(ALPHA, "PROCESSED-young", "PROCESSED", young);
    insert(ALPHA, "FAILED-old", "FAILED", null);
    insert(ALPHA, "REJECTED-old", "REJECTED", old);
    insert(ALPHA, "DEAD-old", "DEAD", null);
    insert(ALPHA, "RECEIVED", "RECEIVED", null);
    insert(BETA, "PROCESSED-old", "PROCESSED", old);
    insert(BETA, "REJECTED-old", "REJECTED", old);

    long deleted = job(InboxRetentionProperties.defaults()).runOnce();

    assertThat(deleted).isEqualTo(2);
    assertThat(handlers(ALPHA))
        .containsExactlyInAnyOrder(
            "PROCESSED-young", "FAILED-old", "REJECTED-old", "DEAD-old", "RECEIVED");
    assertThat(handlers(BETA)).containsExactly("REJECTED-old");
  }

  @Test
  @DisplayName("the cutoff is exclusive and follows the configured days and the clock")
  void cutoffFollowsDaysAndClock() {
    insert(ALPHA, "exactly-7-days", "PROCESSED", NOW.minus(Duration.ofDays(7)));
    insert(ALPHA, "8-days", "PROCESSED", NOW.minus(Duration.ofDays(8)));
    InboxRetentionJob job = job(new InboxRetentionProperties(7, null, null));

    assertThat(job.runOnce()).isEqualTo(1);
    assertThat(handlers(ALPHA)).containsExactly("exactly-7-days");

    clock.advance(Duration.ofMillis(1));
    assertThat(job.runOnce()).isEqualTo(1);
    assertThat(handlers(ALPHA)).isEmpty();
  }

  @Test
  @DisplayName("deletes in batches until no expired row is left")
  void batches() {
    for (int i = 0; i < 5; i++) {
      insert(ALPHA, "old-" + i, "PROCESSED", NOW.minus(Duration.ofDays(40)));
    }
    insert(ALPHA, "young", "PROCESSED", NOW);

    assertThat(store.deleteProcessedBefore(ALPHA, NOW.minus(Duration.ofDays(30)), 2)).isEqualTo(2);
    assertThat(handlers(ALPHA)).hasSize(4);

    assertThat(job(new InboxRetentionProperties(null, null, 2)).runOnce()).isEqualTo(3);
    assertThat(handlers(ALPHA)).containsExactly("young");
  }

  @Test
  @DisplayName("a failing module is skipped; the other modules are still purged")
  void failingModuleDoesNotStopOthers() {
    insert(BETA, "old", "PROCESSED", NOW.minus(Duration.ofDays(40)));
    InboxRetentionJob job =
        new InboxRetentionJob(
            List.of(new ModuleId("no-such-module"), BETA),
            store,
            clock,
            InboxRetentionProperties.defaults(),
            RoundLimiter.forPool(10, null));

    assertThat(job.runOnce()).isEqualTo(1);
    assertThat(handlers(BETA)).isEmpty();
  }

  @Test
  @DisplayName("the scheduled job runs after start and stops cleanly")
  void scheduled() {
    insert(ALPHA, "old", "PROCESSED", NOW.minus(Duration.ofDays(40)));
    InboxRetentionJob job = job(new InboxRetentionProperties(null, Duration.ofMillis(50), null));
    assertThat(job.isRunning()).isFalse();
    job.start();
    job.start(); // idempotent
    try {
      assertThat(job.isRunning()).isTrue();
      await().atMost(Duration.ofSeconds(10)).until(() -> handlers(ALPHA).isEmpty());
    } finally {
      job.stop();
    }
    assertThat(job.isRunning()).isFalse();
    job.stop(); // idempotent
  }

  @Test
  @DisplayName("deleteProcessedBefore rejects a limit below 1 and a null cutoff")
  void storeValidation() {
    assertThatThrownBy(() -> store.deleteProcessedBefore(ALPHA, NOW, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> store.deleteProcessedBefore(ALPHA, null, 1))
        .isInstanceOf(NullPointerException.class);
  }

  private InboxRetentionJob job(InboxRetentionProperties properties) {
    return new InboxRetentionJob(
        List.of(ALPHA, BETA), store, clock, properties, RoundLimiter.forPool(10, null));
  }

  private static List<String> handlers(ModuleId module) {
    return jdbc.sql("SELECT handler_name FROM " + module.schema() + ".inbox")
        .query(String.class)
        .list();
  }

  private static void insert(ModuleId module, String handler, String status, Instant processedAt) {
    jdbc.sql(
            "INSERT INTO "
                + module.schema()
                + ".inbox (event_id, handler_name, source_module, source_position, event_type,"
                + " event_version, aggregate_type, aggregate_id, occurred_at, correlation_id,"
                + " payload, status, attempts, received_at, processed_at) VALUES (:id, :handler,"
                + " 'source', 1, 'Fixture', 1, 'Fixture', 'a', :at, :corr, CAST('{}' AS jsonb),"
                + " :status, 1, :at, :processedAt)")
        .param("id", UUID.randomUUID())
        .param("handler", handler)
        .param("at", NOW.minus(Duration.ofDays(60)).atOffset(ZoneOffset.UTC))
        .param("corr", UUID.randomUUID())
        .param("status", status)
        .param(
            "processedAt",
            processedAt == null ? null : processedAt.atOffset(ZoneOffset.UTC),
            Types.TIMESTAMP_WITH_TIMEZONE)
        .update();
  }
}
