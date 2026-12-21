package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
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
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * §Q P3-KERNEL-UNROUTED-TICKER: the {@code publishUnrouted} throttle runs on a monotonic ticker, so
 * a business clock that stands still (MutableClock in the ITs) does not stop unrouted events from
 * being published.
 */
class OutboxRelayUnroutedTickerIT {

  private static final ModuleId MODULE = new ModuleId("ticker-alpha");
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final long INTERVAL = OutboxRelay.UNROUTED_INTERVAL.toNanos();

  private static DataSource dataSource;
  private static JdbcClient jdbc;

  private final AtomicLong ticker = new AtomicLong(1_000_000_000L);
  private OutboxRelay relay;

  @BeforeAll
  static void migrate() {
    PostgresTestContainer.POSTGRES.start();
    dataSource =
        new DriverManagerDataSource(
            PostgresTestContainer.POSTGRES.getJdbcUrl(),
            PostgresTestContainer.POSTGRES.getUsername(),
            PostgresTestContainer.POSTGRES.getPassword());
    new ModuleFlywayMigrator(dataSource, List.of(ModuleDescriptor.of(MODULE))).migrate();
    jdbc = JdbcClient.create(dataSource);
  }

  @BeforeEach
  void setUp() {
    jdbc.sql("DELETE FROM " + MODULE.schema() + ".outbox").update();
    MutableClock frozen = new MutableClock(NOW); // never advanced in these tests
    HandlerRegistryProvider handlers =
        new HandlerRegistryProvider(
            new StaticListableBeanFactory().getBeanProvider(HandlerSet.class), Set::of);
    JdbcOutboxStore store =
        new JdbcOutboxStore(
            dataSource,
            new JacksonEventSerializer(),
            new KernelSubscriptionRegistry(handlers),
            frozen);
    relay =
        new OutboxRelay(
            List.of(MODULE),
            store,
            (source, record) -> {
              throw new AssertionError("no subscriber, nothing to deliver");
            },
            new DataSourceTransactionManager(dataSource),
            frozen,
            MessagingProperties.defaults(),
            new MessagingSignals(),
            RoundLimiter.forPool(10, null),
            ticker::get);
  }

  @Test
  @DisplayName("frozen business clock: unrouted events are published again once the ticker passes")
  void publishesAgainAfterTickerInterval() {
    UUID first = insertPending();
    relay.relayRound(MODULE);
    assertThat(status(first)).isEqualTo("PUBLISHED");

    UUID second = insertPending();
    ticker.addAndGet(INTERVAL);
    relay.relayRound(MODULE);
    assertThat(status(second)).isEqualTo("PUBLISHED");
  }

  @Test
  @DisplayName("the throttle still holds within the interval")
  void throttleHoldsWithinInterval() {
    relay.relayRound(MODULE);
    UUID event = insertPending();

    ticker.addAndGet(INTERVAL - Duration.ofMillis(1).toNanos());
    relay.relayRound(MODULE);
    assertThat(status(event)).isEqualTo("PENDING");

    ticker.addAndGet(Duration.ofMillis(1).toNanos());
    relay.relayRound(MODULE);
    assertThat(status(event)).isEqualTo("PUBLISHED");
  }

  private static UUID insertPending() {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO "
                + MODULE.schema()
                + ".outbox (event_id, event_type, event_version, aggregate_type, aggregate_id,"
                + " occurred_at, correlation_id, payload) VALUES (:id, 'ticker.Unrouted', 1,"
                + " 'Agg', 'a-1', now(), :corr, '{}'::jsonb)")
        .param("id", id)
        .param("corr", UUID.randomUUID())
        .update();
    return id;
  }

  private static String status(UUID id) {
    return jdbc.sql("SELECT status FROM " + MODULE.schema() + ".outbox WHERE event_id = :id")
        .param("id", id)
        .query(String.class)
        .single();
  }
}
