package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.model.DigestItem;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.repository.DigestItemRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JDBC store of the digest items. Duplicates of the source event are refused without an error. */
public final class JdbcDigestItemRepository implements DigestItemRepository {

  private static final String COLUMNS =
      "id, recipient_id, notification_type, params, source_event_id, created_at, digested_at,"
          + " digest_delivery_id";

  private final JdbcClient jdbc;

  public JdbcDigestItemRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean insertIfAbsent(DigestItem i) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "digest_item (id, recipient_id, notification_type, params, source_event_id,"
                    + " created_at, digested_at, digest_delivery_id) VALUES (:id, :r, :t,"
                    + " CAST(:p AS jsonb), :src, :at, :dat, :del) ON CONFLICT (source_event_id,"
                    + " recipient_id, notification_type) DO NOTHING")
            .param("id", i.id())
            .param("r", i.recipientId().value())
            .param("t", i.type().name())
            .param("p", Sql.json(i.params()))
            .param("src", i.sourceEventId())
            .param("at", Sql.ts(i.createdAt()))
            .param("dat", Sql.ts(i.digestedAt()))
            .param("del", i.digestDeliveryId() == null ? null : i.digestDeliveryId().value())
            .update()
        > 0;
  }

  @Override
  public List<DigestItem> findUndigested(UserAccountId recipient) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "digest_item WHERE recipient_id = :r AND digested_at IS NULL"
                + " ORDER BY created_at, id")
        .param("r", recipient.value())
        .query(JdbcDigestItemRepository::map)
        .list();
  }

  @Override
  public void saveAll(Collection<DigestItem> items) {
    for (DigestItem i : items) {
      jdbc.sql(
              "UPDATE "
                  + T
                  + "digest_item SET digested_at = :dat, digest_delivery_id = :del WHERE id = :id")
          .param("dat", Sql.ts(i.digestedAt()))
          .param("del", i.digestDeliveryId() == null ? null : i.digestDeliveryId().value())
          .param("id", i.id())
          .update();
    }
  }

  @Override
  public List<UserAccountId> claimPendingRecipients(int limit) {
    return jdbc.sql(
            "SELECT DISTINCT recipient_id FROM "
                + T
                + "digest_item WHERE digested_at IS NULL ORDER BY recipient_id LIMIT :limit")
        .param("limit", limit)
        .query((rs, n) -> new UserAccountId(Sql.uuid(rs, "recipient_id")))
        .list();
  }

  @Override
  public int deleteByRecipient(UserAccountId recipient) {
    return jdbc.sql("DELETE FROM " + T + "digest_item WHERE recipient_id = :r")
        .param("r", recipient.value())
        .update();
  }

  @Override
  public List<DigestItem> findByDigestDelivery(DeliveryId delivery) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "digest_item WHERE digest_delivery_id = :d ORDER BY created_at, id")
        .param("d", delivery.value())
        .query(JdbcDigestItemRepository::map)
        .list();
  }

  private static DigestItem map(ResultSet rs, int row) throws SQLException {
    java.util.UUID del = Sql.uuid(rs, "digest_delivery_id");
    return DigestItem.restore(
        Sql.uuid(rs, "id"),
        new UserAccountId(Sql.uuid(rs, "recipient_id")),
        NotificationType.valueOf(rs.getString("notification_type")),
        Sql.params(rs, "params"),
        Sql.uuid(rs, "source_event_id"),
        Sql.instant(rs, "created_at"),
        Sql.instant(rs, "digested_at"),
        del == null ? null : new DeliveryId(del));
  }
}
