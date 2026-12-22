package org.jobsite.buildingblocks.infrastructure.messaging;

import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.EventTypeRegistry;
import org.jobsite.buildingblocks.application.messaging.InboxRecord;
import org.jobsite.buildingblocks.application.messaging.InboxStatus;
import org.jobsite.buildingblocks.application.messaging.InboxStore;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link InboxStore} over {@code <schema>.inbox} (Foundations §6.3): dedupe by {@code (event_id,
 * handler_name)} (K-60), readiness respecting the order per aggregate (K-63), retries and dead
 * letters (K-62, K-65).
 */
public final class JdbcInboxStore implements InboxStore {

  private static final Logger log = LoggerFactory.getLogger(JdbcInboxStore.class);

  /** Status guard of every {@code mark*}: only an open row changes (review S2). */
  private static final String OPEN_STATUS = " AND status IN ('RECEIVED', 'FAILED')";

  private final JdbcClient jdbc;
  private final JacksonEventSerializer serializer;
  private final EventTypeRegistry types;
  private final Clock clock;

  /** Creates the store. */
  public JdbcInboxStore(
      DataSource dataSource,
      JacksonEventSerializer serializer,
      EventTypeRegistry types,
      Clock clock) {
    this.jdbc = JdbcClient.create(Objects.requireNonNull(dataSource, "dataSource"));
    this.serializer = Objects.requireNonNull(serializer, "serializer");
    this.types = Objects.requireNonNull(types, "types");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public boolean receive(
      ModuleId subscriber, String handlerName, ModuleId source, OutboxRecord record) {
    EventEnvelope<?> e = record.envelope();
    int inserted =
        jdbc.sql(
                "INSERT INTO "
                    + subscriber.schema()
                    + ".inbox (event_id, handler_name, source_module, source_position, event_type,"
                    + " event_version, aggregate_type, aggregate_id, occurred_at, correlation_id,"
                    + " causation_id, payload, status, attempts, received_at)"
                    + " VALUES (:eventId, :handler, :source, :position, :eventType, :version,"
                    + " :aggregateType, :aggregateId, :occurredAt, :correlationId, :causationId,"
                    + " CAST(:payload AS jsonb), 'RECEIVED', 0, :receivedAt)"
                    + " ON CONFLICT (event_id, handler_name) DO NOTHING")
            .param("eventId", e.eventId())
            .param("handler", handlerName)
            .param("source", source.folder())
            .param("position", record.position())
            .param("eventType", e.eventType())
            .param("version", e.version())
            .param("aggregateType", e.aggregateType())
            .param("aggregateId", e.aggregateId())
            .param("occurredAt", Rows.utc(e.occurredAt()), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("correlationId", e.correlationId())
            .param("causationId", e.causationId(), Types.OTHER)
            .param("payload", serializer.serialize(e.payload()))
            .param("receivedAt", Rows.utc(clock.instant()), Types.TIMESTAMP_WITH_TIMEZONE)
            .update();
    return inserted == 1;
  }

  @Override
  public List<InboxRecord> fetchReady(ModuleId subscriber, int limit, Instant now) {
    String schema = subscriber.schema();
    List<RawRow> rows =
        jdbc.sql(
                "SELECT i.event_id, i.handler_name, i.source_module, i.source_position,"
                    + " i.event_type, i.event_version, i.aggregate_type, i.aggregate_id,"
                    + " i.occurred_at, i.correlation_id, i.causation_id, i.payload::text AS payload,"
                    + " i.attempts, i.status FROM "
                    + schema
                    + ".inbox i WHERE (i.status = 'RECEIVED'"
                    + " OR (i.status = 'FAILED' AND i.next_attempt_at <= :now))"
                    + " AND NOT EXISTS (SELECT 1 FROM "
                    + schema
                    + ".inbox p WHERE p.handler_name = i.handler_name"
                    + " AND p.source_module = i.source_module AND p.aggregate_type = i.aggregate_type"
                    + " AND p.aggregate_id = i.aggregate_id AND p.source_position < i.source_position"
                    + " AND p.status IN ('RECEIVED', 'FAILED', 'DEAD'))"
                    + " ORDER BY i.source_position, i.handler_name LIMIT :limit")
            .param("now", Rows.utc(now), Types.TIMESTAMP_WITH_TIMEZONE)
            .param("limit", limit)
            .query((rs, n) ->
                new RawRow(
                    Rows.uuid(rs, "event_id"),
                    rs.getString("handler_name"),
                    rs.getString("source_module"),
                    rs.getLong("source_position"),
                    rs.getString("event_type"),
                    rs.getInt("event_version"),
                    rs.getString("aggregate_type"),
                    rs.getString("aggregate_id"),
                    Rows.instant(rs, "occurred_at"),
                    Rows.uuid(rs, "correlation_id"),
                    Rows.uuid(rs, "causation_id"),
                    rs.getString("payload"),
                    rs.getInt("attempts"),
                    InboxStatus.valueOf(rs.getString("status"))))
            .list();
    List<InboxRecord> records = new ArrayList<>(rows.size());
    for (RawRow row : rows) {
      try {
        records.add(row.toRecord(types, serializer));
      } catch (RuntimeException e) {
        log.error(
            "Inbox {} row ({}, {}) cannot be read; parked as DEAD",
            subscriber,
            row.eventId(),
            row.handlerName(),
            e);
        markDead(subscriber, row.eventId(), row.handlerName(), Rows.describe(e), now);
      }
    }
    return records;
  }

  /**
   * Claims an open row for the current transaction ({@code FOR UPDATE SKIP LOCKED}, review S2).
   * Another instance or thread handling the same row makes this return {@code false}, so a handler
   * succeeds at most once per row (§6.3 item 4).
   */
  public boolean claim(ModuleId subscriber, UUID eventId, String handlerName) {
    return !jdbc.sql(
            "SELECT 1 FROM "
                + subscriber.schema()
                + ".inbox WHERE event_id = :eventId AND handler_name = :handler"
                + OPEN_STATUS
                + " FOR UPDATE SKIP LOCKED")
        .param("eventId", eventId)
        .param("handler", handlerName)
        .query(Integer.class)
        .list()
        .isEmpty();
  }

  @Override
  public void markProcessed(ModuleId subscriber, UUID eventId, String handlerName, Instant at) {
    jdbc.sql(
            "UPDATE "
                + subscriber.schema()
                + ".inbox SET status = 'PROCESSED', attempts = attempts + 1, processed_at = :at,"
                + " next_attempt_at = NULL, last_error = NULL"
                + " WHERE event_id = :eventId AND handler_name = :handler"
                + OPEN_STATUS)
        .param("at", Rows.utc(at), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("eventId", eventId)
        .param("handler", handlerName)
        .update();
  }

  @Override
  public void markRejected(
      ModuleId subscriber, UUID eventId, String handlerName, Error error, Instant at) {
    jdbc.sql(
            "UPDATE "
                + subscriber.schema()
                + ".inbox SET status = 'REJECTED', attempts = attempts + 1, processed_at = :at,"
                + " next_attempt_at = NULL, last_error = :error"
                + " WHERE event_id = :eventId AND handler_name = :handler"
                + OPEN_STATUS)
        .param("at", Rows.utc(at), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("error", Rows.errorText(error.code() + ": " + error.message()))
        .param("eventId", eventId)
        .param("handler", handlerName)
        .update();
  }

  @Override
  public void markFailed(
      ModuleId subscriber, UUID eventId, String handlerName, String error, Instant nextAttemptAt) {
    jdbc.sql(
            "UPDATE "
                + subscriber.schema()
                + ".inbox SET status = 'FAILED', attempts = attempts + 1,"
                + " next_attempt_at = :next, last_error = :error"
                + " WHERE event_id = :eventId AND handler_name = :handler"
                + OPEN_STATUS)
        .param("next", Rows.utc(nextAttemptAt), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("error", Rows.errorText(error))
        .param("eventId", eventId)
        .param("handler", handlerName)
        .update();
  }

  @Override
  public void markDead(
      ModuleId subscriber, UUID eventId, String handlerName, String error, Instant at) {
    jdbc.sql(
            "UPDATE "
                + subscriber.schema()
                + ".inbox SET status = 'DEAD', attempts = attempts + 1, next_attempt_at = NULL,"
                + " last_error = :error WHERE event_id = :eventId AND handler_name = :handler"
                + OPEN_STATUS)
        .param("error", Rows.errorText(error))
        .param("eventId", eventId)
        .param("handler", handlerName)
        .update();
  }

  /**
   * Replay of a dead letter (Foundations §6.3 item 8): a DEAD row goes back to RECEIVED with {@code
   * attempts = 0}.
   *
   * @return {@code false} if there is no DEAD row with this key
   */
  public boolean replay(ModuleId subscriber, UUID eventId, String handlerName) {
    return jdbc.sql(
                "UPDATE "
                    + subscriber.schema()
                    + ".inbox SET status = 'RECEIVED', attempts = 0, next_attempt_at = NULL,"
                    + " last_error = NULL, processed_at = NULL"
                    + " WHERE event_id = :eventId AND handler_name = :handler AND status = 'DEAD'")
            .param("eventId", eventId)
            .param("handler", handlerName)
            .update()
        == 1;
  }

  /**
   * Inbox retention (questions.md §M G1-RET): deletes up to {@code limit} PROCESSED rows whose
   * {@code processed_at} is before {@code cutoff}. Rows in any other status are never deleted.
   *
   * @return the number of deleted rows
   */
  public int deleteProcessedBefore(ModuleId subscriber, Instant cutoff, int limit) {
    Objects.requireNonNull(cutoff, "cutoff");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1, was " + limit);
    }
    String schema = subscriber.schema();
    return jdbc.sql(
            "DELETE FROM "
                + schema
                + ".inbox WHERE ctid IN (SELECT ctid FROM "
                + schema
                + ".inbox WHERE status = 'PROCESSED' AND processed_at < :cutoff LIMIT :limit)")
        .param("cutoff", Rows.utc(cutoff), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("limit", limit)
        .update();
  }

  /**
   * Inbox payload retention (P3-OUTBOX-PII): replaces the payload of up to {@code limit} PROCESSED
   * or REJECTED rows handled before {@code cutoff} by an empty JSON object and sets {@code
   * payload_scrubbed_at = at}, and cuts {@code last_error} down to the error code (a REJECTED row
   * holds {@code "<code>: <message>"}, review KERNEL-W3 S2). The row and its dedupe key stay;
   * RECEIVED, FAILED and DEAD rows are never touched. Rows another transaction holds are skipped
   * ({@code SKIP LOCKED}).
   *
   * @return the number of scrubbed rows
   */
  public int scrubPayloadsBefore(ModuleId subscriber, Instant cutoff, Instant at, int limit) {
    Objects.requireNonNull(cutoff, "cutoff");
    Objects.requireNonNull(at, "at");
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1, was " + limit);
    }
    String schema = subscriber.schema();
    // MATERIALIZED: a locking LIMIT subquery inside IN (...) may be rescanned per row
    return jdbc.sql(
            "WITH batch AS MATERIALIZED (SELECT event_id, handler_name FROM "
                + schema
                + ".inbox WHERE status IN ('PROCESSED', 'REJECTED') AND processed_at < :cutoff"
                + " AND payload_scrubbed_at IS NULL LIMIT :limit FOR UPDATE SKIP LOCKED)"
                + " UPDATE "
                + schema
                + ".inbox i SET payload = CAST('{}' AS jsonb), payload_scrubbed_at = :at,"
                // markRejected writes "<code>: <message>"; the message may hold personal values
                + " last_error = split_part(i.last_error, ': ', 1)"
                + " FROM batch WHERE i.event_id = batch.event_id"
                + " AND i.handler_name = batch.handler_name"
                + " AND i.status IN ('PROCESSED', 'REJECTED')")
        .param("at", Rows.utc(at), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("cutoff", Rows.utc(cutoff), Types.TIMESTAMP_WITH_TIMEZONE)
        .param("limit", limit)
        .update();
  }

  /** DEAD rows per handler of the module (metric and health detail, §6.3 item 8). */
  public Map<String, Long> countDeadByHandler(ModuleId subscriber) {
    Map<String, Long> counts = new LinkedHashMap<>();
    jdbc.sql(
            "SELECT handler_name, count(*) AS n FROM "
                + subscriber.schema()
                + ".inbox WHERE status = 'DEAD' GROUP BY handler_name ORDER BY handler_name")
        .query(rs -> {
          counts.put(rs.getString("handler_name"), rs.getLong("n"));
        });
    return counts;
  }

  private record RawRow(
      UUID eventId,
      String handlerName,
      String source,
      long sourcePosition,
      String eventType,
      int version,
      String aggregateType,
      String aggregateId,
      Instant occurredAt,
      UUID correlationId,
      UUID causationId,
      String payload,
      int attempts,
      InboxStatus status) {

    InboxRecord toRecord(EventTypeRegistry types, JacksonEventSerializer serializer) {
      Class<? extends IntegrationEvent> type = types.resolve(eventType, version);
      IntegrationEvent event = serializer.deserialize(payload, type);
      return new InboxRecord(
          eventId,
          handlerName,
          new ModuleId(source),
          sourcePosition,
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
          attempts,
          status);
    }
  }
}
