package org.jobsite.buildingblocks.infrastructure.messaging;

import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.application.messaging.OutboxStore;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link OutboxStore} over {@code <schema>.outbox} (Foundations §6.2 item 3). Uses the
 * transaction-bound connection of the current Spring transaction, so {@link #append} commits or
 * rolls back with the aggregate (K-50, K-51).
 *
 * <p>In process, only event types with a subscriber are fetched for delivery; {@link
 * #publishUnrouted} marks the others PUBLISHED (K-54).
 */
public final class JdbcOutboxStore implements OutboxStore {

  private static final Logger log = LoggerFactory.getLogger(JdbcOutboxStore.class);
  private static final Duration UNREADABLE_RETRY = Duration.ofMinutes(10);

  private final JdbcClient jdbc;
  private final JacksonEventSerializer serializer;
  private final KernelSubscriptionRegistry subscriptions;
  private final Clock clock;

  /** Creates the store. */
  public JdbcOutboxStore(
      DataSource dataSource,
      JacksonEventSerializer serializer,
      KernelSubscriptionRegistry subscriptions,
      Clock clock) {
    this.jdbc = JdbcClient.create(Objects.requireNonNull(dataSource, "dataSource"));
    this.serializer = Objects.requireNonNull(serializer, "serializer");
    this.subscriptions = Objects.requireNonNull(subscriptions, "subscriptions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public void append(ModuleId module, EventEnvelope<?> envelope) {
    jdbc.sql(
            "INSERT INTO "
                + module.schema()
                + ".outbox (event_id, event_type, event_version, aggregate_type, aggregate_id,"
                + " occurred_at, correlation_id, causation_id, payload)"
                + " VALUES (:eventId, :eventType, :version, :aggregateType, :aggregateId,"
                + " :occurredAt, :correlationId, :causationId, CAST(:payload AS jsonb))")
        .param("eventId", envelope.eventId())
        .param("eventType", envelope.eventType())
        .param("version", envelope.version())
        .param("aggregateType", envelope.aggregateType())
        .param("aggregateId", envelope.aggregateId())
        .param("occurredAt", Rows.utc(envelope.occurredAt()), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("correlationId", envelope.correlationId())
        .param("causationId", envelope.causationId(), Types.OTHER)
        .param("payload", serializer.serialize(envelope.payload()))
        .update();
  }

  /**
   * Marks every pending row whose event type has no in-process subscriber as PUBLISHED (K-54).
   *
   * @return the number of rows marked
   */
  public int publishUnrouted(ModuleId module, Instant at) {
    Set<String> routed = subscriptions.subscribedEventTypes();
    String sql =
        "UPDATE "
            + module.schema()
            + ".outbox SET status = 'PUBLISHED', published_at = :at, last_error = NULL"
            + " WHERE status = 'PENDING'"
            + (routed.isEmpty() ? "" : " AND event_type NOT IN (:routed)");
    JdbcClient.StatementSpec statement =
        jdbc.sql(sql).param("at", Rows.utc(at), Types.TIMESTAMP_WITH_TIMEZONE);
    if (!routed.isEmpty()) {
      statement = statement.param("routed", List.copyOf(routed));
    }
    return statement.update();
  }

  @Override
  public List<OutboxRecord> fetchPending(ModuleId module, int limit) {
    Set<String> routed = subscriptions.subscribedEventTypes();
    if (routed.isEmpty()) {
      return List.of();
    }
    String schema = module.schema();
    List<RawRow> rows =
        jdbc.sql(
                "SELECT o.position, o.event_id, o.event_type, o.event_version, o.aggregate_type,"
                    + " o.aggregate_id, o.occurred_at, o.correlation_id, o.causation_id,"
                    + " o.payload::text AS payload, o.attempts FROM "
                    + schema
                    + ".outbox o WHERE o.status = 'PENDING' AND o.event_type IN (:routed)"
                    + " AND (o.next_attempt_at IS NULL OR o.next_attempt_at <= :now)"
                    + " AND NOT EXISTS (SELECT 1 FROM "
                    + schema
                    + ".outbox p WHERE p.status = 'PENDING'"
                    + " AND p.aggregate_type = o.aggregate_type AND p.aggregate_id = o.aggregate_id"
                    + " AND p.position < o.position)"
                    + " ORDER BY o.position LIMIT :limit FOR UPDATE OF o SKIP LOCKED")
            .param("routed", List.copyOf(routed))
            .param("now", Rows.utc(clock.instant()), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("limit", limit)
            .query((rs, n) ->
                new RawRow(
                    rs.getLong("position"),
                    Rows.uuid(rs, "event_id"),
                    rs.getString("event_type"),
                    rs.getInt("event_version"),
                    rs.getString("aggregate_type"),
                    rs.getString("aggregate_id"),
                    Rows.instant(rs, "occurred_at"),
                    Rows.uuid(rs, "correlation_id"),
                    Rows.uuid(rs, "causation_id"),
                    rs.getString("payload"),
                    rs.getInt("attempts")))
            .list();
    List<OutboxRecord> records = new ArrayList<>(rows.size());
    for (RawRow row : rows) {
      try {
        records.add(row.toRecord(subscriptions, serializer));
      } catch (RuntimeException e) {
        log.error(
            "Outbox {} event {} ({}) cannot be read; retrying in {}",
            module,
            row.eventId(),
            row.eventType(),
            UNREADABLE_RETRY,
            e);
        markFailed(module, row.eventId(), Rows.describe(e), clock.instant().plus(UNREADABLE_RETRY));
      }
    }
    return records;
  }

  @Override
  public void markPublished(ModuleId module, UUID eventId, Instant at) {
    jdbc.sql(
            "UPDATE "
                + module.schema()
                + ".outbox SET status = 'PUBLISHED', published_at = :at, last_error = NULL,"
                + " next_attempt_at = NULL WHERE event_id = :eventId")
        .param("at", Rows.utc(at), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("eventId", eventId)
        .update();
  }

  @Override
  public void markFailed(ModuleId module, UUID eventId, String error, Instant nextAttemptAt) {
    jdbc.sql(
            "UPDATE "
                + module.schema()
                + ".outbox SET attempts = attempts + 1, last_error = :error,"
                + " next_attempt_at = :next WHERE event_id = :eventId")
        .param("error", Rows.errorText(error))
        .param("next", Rows.utc(nextAttemptAt), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("eventId", eventId)
        .update();
  }

  /**
   * Hides claimed rows from other relay rounds until {@code until} (the relay's lease); {@code
   * markPublished} / {@code markFailed} replace it.
   */
  public void lease(ModuleId module, List<UUID> eventIds, Instant until) {
    if (eventIds.isEmpty()) {
      return;
    }
    jdbc.sql(
            "UPDATE "
                + module.schema()
                + ".outbox SET next_attempt_at = :until WHERE event_id IN (:ids)")
        .param("until", Rows.utc(until), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("ids", eventIds)
        .update();
  }

  /**
   * Outbox retention (P3-OUTBOX-PII): deletes up to {@code limit} PUBLISHED rows published before
   * {@code cutoff}. PENDING rows (new or failing) are never deleted. Rows another transaction holds
   * are skipped ({@code SKIP LOCKED}), so several instances can run this at once on disjoint rows.
   *
   * @return the number of deleted rows
   */
  public int deletePublishedBefore(ModuleId module, Instant cutoff, int limit) {
    Objects.requireNonNull(cutoff, "cutoff");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1, was " + limit);
    }
    String schema = module.schema();
    // MATERIALIZED: as "position IN (SELECT ... LIMIT ...)" PostgreSQL may rescan the locking
    // subquery per row and delete more than :limit rows
    return jdbc.sql(
            "WITH batch AS MATERIALIZED (SELECT position FROM "
                + schema
                + ".outbox WHERE status = 'PUBLISHED' AND published_at < :cutoff"
                + " LIMIT :limit FOR UPDATE SKIP LOCKED)"
                + " DELETE FROM "
                + schema
                + ".outbox o USING batch WHERE o.position = batch.position"
                + " AND o.status = 'PUBLISHED'")
        .param("cutoff", Rows.utc(cutoff), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("limit", limit)
        .update();
  }

  /** PENDING rows that failed at least once (health detail, review N2). */
  public long countFailing(ModuleId module) {
    return jdbc.sql(
            "SELECT count(*) FROM "
                + module.schema()
                + ".outbox WHERE status = 'PENDING' AND attempts > 0")
        .query(Long.class)
        .single();
  }

  /** Number of PENDING rows (health detail). */
  public long countPending(ModuleId module) {
    return jdbc.sql("SELECT count(*) FROM " + module.schema() + ".outbox WHERE status = 'PENDING'")
        .query(Long.class)
        .single();
  }

  private record RawRow(
      long position,
      UUID eventId,
      String eventType,
      int version,
      String aggregateType,
      String aggregateId,
      Instant occurredAt,
      UUID correlationId,
      UUID causationId,
      String payload,
      int attempts) {

    OutboxRecord toRecord(KernelSubscriptionRegistry types, JacksonEventSerializer serializer) {
      Class<? extends IntegrationEvent> type = types.resolve(eventType, version);
      IntegrationEvent event = serializer.deserialize(payload, type);
      return new OutboxRecord(
          position,
          new EventEnvelope<>(
              eventId,
              eventType,
              version,
              occurredAt,
              aggregateType,
              aggregateId,
              correlationId,
              causationId,
              event),
          attempts);
    }
  }
}
