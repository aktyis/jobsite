package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.ContactSource;
import org.jobsite.notification.domain.model.Delivery;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.repository.DeliveryLogReadRepository;
import org.jobsite.notification.domain.repository.DeliveryRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC store of the deliveries (write side and the admin log). {@link #claimDue} is one atomic
 * statement: the due rows are locked with {@code FOR UPDATE SKIP LOCKED} and leased in the same
 * statement, so several nodes never claim the same delivery and no connection is held afterwards.
 */
public final class JdbcDeliveryRepository implements DeliveryRepository, DeliveryLogReadRepository {

  private static final String COLUMNS =
      "id, recipient_id, notification_type, channel, template_key, params, source_event_id,"
          + " contact_source, status, attempts, next_attempt_at, masked_address, last_error_code,"
          + " provider_message_id, created_at, sent_at, final_at, version";

  private final JdbcClient jdbc;

  public JdbcDeliveryRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<Delivery> findById(DeliveryId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + T + "delivery WHERE id = :id")
        .param("id", id.value())
        .query(JdbcDeliveryRepository::map)
        .optional();
  }

  @Override
  public boolean insertIfAbsent(Delivery d) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "delivery (id, recipient_id, notification_type, channel, template_key,"
                    + " params, source_event_id, contact_source, status, attempts, next_attempt_at,"
                    + " masked_address, last_error_code, provider_message_id, created_at, sent_at,"
                    + " final_at, version) VALUES (:id, :r, :t, :c, :k, CAST(:p AS jsonb), :src,"
                    + " :cs, :status, :attempts, :next, :masked, :err, :prov, :created, :sent,"
                    + " :final, 0) ON CONFLICT (source_event_id, recipient_id, notification_type,"
                    + " channel) WHERE source_event_id IS NOT NULL DO NOTHING")
            .params(parameters(d))
            .update()
        > 0;
  }

  @Override
  public void save(Delivery d) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "delivery SET params = CAST(:p AS jsonb), status = :status,"
                    + " attempts = :attempts, next_attempt_at = :next, masked_address = :masked,"
                    + " last_error_code = :err, provider_message_id = :prov, sent_at = :sent,"
                    + " final_at = :final, version = version + 1"
                    + " WHERE id = :id AND version = :version")
            .params(parameters(d))
            .param("version", d.version())
            .update();
    if (updated == 0) {
      throw new OptimisticLockingFailureException(
          "delivery " + d.id().value() + " was changed concurrently");
    }
  }

  @Override
  public List<Delivery> findByRecipientSince(UserAccountId recipient, Instant since) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "delivery WHERE recipient_id = :r AND created_at >= :since ORDER BY created_at, id")
        .param("r", recipient.value())
        .param("since", Sql.ts(since))
        .query(JdbcDeliveryRepository::map)
        .list();
  }

  @Override
  public List<Delivery> findByRecipient(UserAccountId recipient) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "delivery WHERE recipient_id = :r ORDER BY created_at, id")
        .param("r", recipient.value())
        .query(JdbcDeliveryRepository::map)
        .list();
  }

  @Override
  public List<DeliveryId> claimDue(Instant now, Duration lease, int limit) {
    return jdbc.sql(
            "UPDATE "
                + T
                + "delivery SET next_attempt_at = :leaseUntil WHERE id IN (SELECT id FROM "
                + T
                + "delivery WHERE status = 'PENDING' AND next_attempt_at <= :now"
                + " ORDER BY next_attempt_at, id LIMIT :limit FOR UPDATE SKIP LOCKED)"
                + " RETURNING id")
        .param("leaseUntil", Sql.ts(now.plus(lease)))
        .param("now", Sql.ts(now))
        .param("limit", limit)
        .query((rs, n) -> new DeliveryId(Sql.uuid(rs, "id")))
        .list();
  }

  @Override
  public int anonymiseForRecipient(UserAccountId recipient) {
    return jdbc.sql(
            "UPDATE "
                + T
                + "delivery SET masked_address = NULL, params = '{}'::jsonb"
                + " WHERE recipient_id = :r AND (masked_address IS NOT NULL OR params <> '{}'::jsonb)")
        .param("r", recipient.value())
        .update();
  }

  // ------------------------------------------------------------------ admin log

  @Override
  public List<Delivery> search(DeliveryFilter filter, int page, int size) {
    Map<String, Object> params = new HashMap<>();
    String where = where(filter, params);
    params.put("size", size);
    params.put("offset", (long) page * size);
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "delivery"
                + where
                + " ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset")
        .params(params)
        .query(JdbcDeliveryRepository::map)
        .list();
  }

  @Override
  public long count(DeliveryFilter filter) {
    Map<String, Object> params = new HashMap<>();
    String where = where(filter, params);
    return jdbc.sql("SELECT count(*) FROM " + T + "delivery" + where)
        .params(params)
        .query(Long.class)
        .single();
  }

  private static String where(DeliveryFilter f, Map<String, Object> params) {
    List<String> parts = new ArrayList<>();
    if (f.recipient() != null) {
      parts.add("recipient_id = :recipient");
      params.put("recipient", f.recipient().value());
    }
    if (f.type() != null) {
      parts.add("notification_type = :type");
      params.put("type", f.type().name());
    }
    if (f.channel() != null) {
      parts.add("channel = :channel");
      params.put("channel", f.channel().name());
    }
    if (f.status() != null) {
      parts.add("status = :status");
      params.put("status", f.status().name());
    }
    if (f.from() != null) {
      parts.add("created_at >= :from");
      params.put("from", Sql.ts(f.from()));
    }
    if (f.to() != null) {
      parts.add("created_at <= :to");
      params.put("to", Sql.ts(f.to()));
    }
    return parts.isEmpty() ? "" : " WHERE " + String.join(" AND ", parts);
  }

  // ------------------------------------------------------------------ mapping

  private static Map<String, Object> parameters(Delivery d) {
    Map<String, Object> p = new HashMap<>();
    p.put("id", d.id().value());
    p.put("r", d.recipientId().value());
    p.put("t", d.type().name());
    p.put("c", d.channel().name());
    p.put("k", d.templateKey().value());
    p.put("p", Sql.json(d.params()));
    p.put("src", d.sourceEventId());
    p.put("cs", d.contactSource().name());
    p.put("status", d.status().name());
    p.put("attempts", d.attempts());
    p.put("next", Sql.ts(d.nextAttemptAt()));
    p.put("masked", d.maskedAddress());
    p.put("err", d.lastErrorCode());
    p.put("prov", d.providerMessageId());
    p.put("created", Sql.ts(d.createdAt()));
    p.put("sent", Sql.ts(d.sentAt()));
    p.put("final", Sql.ts(d.finalAt()));
    return p;
  }

  private static Delivery map(ResultSet rs, int row) throws SQLException {
    UUID source = Sql.uuid(rs, "source_event_id");
    return Delivery.restore(
        new DeliveryId(Sql.uuid(rs, "id")),
        new UserAccountId(Sql.uuid(rs, "recipient_id")),
        NotificationType.valueOf(rs.getString("notification_type")),
        Channel.valueOf(rs.getString("channel")),
        new TemplateKey(rs.getString("template_key")),
        Sql.params(rs, "params"),
        source,
        ContactSource.valueOf(rs.getString("contact_source")),
        DeliveryStatus.valueOf(rs.getString("status")),
        rs.getInt("attempts"),
        Sql.instant(rs, "next_attempt_at"),
        rs.getString("masked_address"),
        rs.getString("last_error_code"),
        rs.getString("provider_message_id"),
        Sql.instant(rs, "created_at"),
        Sql.instant(rs, "sent_at"),
        Sql.instant(rs, "final_at"),
        rs.getLong("version"));
  }
}
