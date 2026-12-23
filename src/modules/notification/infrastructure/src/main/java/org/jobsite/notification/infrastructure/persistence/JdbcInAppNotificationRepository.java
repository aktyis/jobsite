package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.application.InAppNotificationHub;
import org.jobsite.notification.domain.model.InAppNotification;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.NotificationCategory;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.repository.InAppNotificationReadRepository;
import org.jobsite.notification.domain.repository.InAppNotificationRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * JDBC store of the in-app items (write and read side). Duplicates of the source event are refused
 * with {@code ON CONFLICT DO NOTHING}, which keeps the surrounding transaction usable. Live streams
 * are told after the commit.
 */
public final class JdbcInAppNotificationRepository
    implements InAppNotificationRepository, InAppNotificationReadRepository {

  private static final String COLUMNS =
      "id, recipient_id, notification_type, category, params, action_path, source_event_id,"
          + " created_at, read_at, deleted_at, version";

  private final JdbcClient jdbc;
  private final InAppNotificationHub hub;

  public JdbcInAppNotificationRepository(JdbcClient jdbc, InAppNotificationHub hub) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.hub = Objects.requireNonNull(hub, "hub");
  }

  @Override
  public Optional<InAppNotification> findById(InAppNotificationId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + T + "in_app_notification WHERE id = :id")
        .param("id", id.value())
        .query(JdbcInAppNotificationRepository::map)
        .optional();
  }

  @Override
  public boolean insertIfAbsent(InAppNotification i) {
    int inserted =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "in_app_notification (id, recipient_id, notification_type, category, params,"
                    + " action_path, source_event_id, created_at, read_at, deleted_at, version)"
                    + " VALUES (:id, :r, :t, :c, CAST(:p AS jsonb), :path, :src, :at, :read, :del, 0)"
                    + " ON CONFLICT (source_event_id, recipient_id, notification_type) DO NOTHING")
            .param("id", i.id().value())
            .param("r", i.recipientId().value())
            .param("t", i.type().name())
            .param("c", i.category().name())
            .param("p", Sql.json(i.params()))
            .param("path", i.actionPath())
            .param("src", i.sourceEventId())
            .param("at", Sql.ts(i.createdAt()))
            .param("read", Sql.ts(i.readAt()))
            .param("del", Sql.ts(i.deletedAt()))
            .update();
    if (inserted == 0) {
      return false;
    }
    afterCommit(() -> hub.publishCreated(i.recipientId(), i.id()));
    return true;
  }

  @Override
  public void save(InAppNotification i) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "in_app_notification SET read_at = :read, deleted_at = :del,"
                    + " version = version + 1 WHERE id = :id AND version = :v")
            .param("read", Sql.ts(i.readAt()))
            .param("del", Sql.ts(i.deletedAt()))
            .param("id", i.id().value())
            .param("v", i.version())
            .update();
    if (updated == 0) {
      throw new OptimisticLockingFailureException(
          "in-app notification " + i.id().value() + " was changed concurrently");
    }
    afterCommit(() -> hub.publishChanged(i.recipientId()));
  }

  @Override
  public List<InAppNotification> findUnreadByRecipient(UserAccountId recipient) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "in_app_notification WHERE recipient_id = :r AND read_at IS NULL"
                + " AND deleted_at IS NULL ORDER BY created_at, id")
        .param("r", recipient.value())
        .query(JdbcInAppNotificationRepository::map)
        .list();
  }

  @Override
  public int deleteByRecipient(UserAccountId recipient) {
    return jdbc.sql("DELETE FROM " + T + "in_app_notification WHERE recipient_id = :r")
        .param("r", recipient.value())
        .update();
  }

  @Override
  public List<InAppNotification> page(
      UserAccountId recipient, boolean unreadOnly, int page, int size) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "in_app_notification WHERE recipient_id = :r AND deleted_at IS NULL"
                + (unreadOnly ? " AND read_at IS NULL" : "")
                + " ORDER BY created_at DESC, id DESC LIMIT :size OFFSET :offset")
        .param("r", recipient.value())
        .param("size", size)
        .param("offset", (long) page * size)
        .query(JdbcInAppNotificationRepository::map)
        .list();
  }

  @Override
  public long count(UserAccountId recipient, boolean unreadOnly) {
    return jdbc.sql(
            "SELECT count(*) FROM "
                + T
                + "in_app_notification WHERE recipient_id = :r AND deleted_at IS NULL"
                + (unreadOnly ? " AND read_at IS NULL" : ""))
        .param("r", recipient.value())
        .query(Long.class)
        .single();
  }

  private static void afterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              action.run();
            }
          });
    } else {
      action.run();
    }
  }

  private static InAppNotification map(ResultSet rs, int row) throws SQLException {
    return InAppNotification.restore(
        new InAppNotificationId(Sql.uuid(rs, "id")),
        new UserAccountId(Sql.uuid(rs, "recipient_id")),
        NotificationType.valueOf(rs.getString("notification_type")),
        NotificationCategory.valueOf(rs.getString("category")),
        Sql.params(rs, "params"),
        rs.getString("action_path"),
        Sql.uuid(rs, "source_event_id"),
        Sql.instant(rs, "created_at"),
        Sql.instant(rs, "read_at"),
        Sql.instant(rs, "deleted_at"),
        rs.getLong("version"));
  }
}
