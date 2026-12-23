package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.NotificationTemplate;
import org.jobsite.notification.domain.model.TemplateId;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.repository.NotificationTemplateRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JDBC store of the template versions; an update is guarded by the version. */
public final class JdbcNotificationTemplateRepository implements NotificationTemplateRepository {

  private static final String COLUMNS =
      "id, template_key, channel, language, subject, body, updated_by, updated_at, version";

  private final JdbcClient jdbc;

  public JdbcNotificationTemplateRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<NotificationTemplate> find(TemplateKey key, Channel channel, Language language) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "notification_template WHERE template_key = :k AND channel = :c AND language = :l")
        .param("k", key.value())
        .param("c", channel.name())
        .param("l", language.name())
        .query(JdbcNotificationTemplateRepository::map)
        .optional();
  }

  @Override
  public List<NotificationTemplate> findByKey(TemplateKey key) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "notification_template WHERE template_key = :k ORDER BY channel, language")
        .param("k", key.value())
        .query(JdbcNotificationTemplateRepository::map)
        .list();
  }

  @Override
  public List<NotificationTemplate> findAll() {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "notification_template ORDER BY template_key, channel, language")
        .query(JdbcNotificationTemplateRepository::map)
        .list();
  }

  @Override
  public void save(NotificationTemplate t) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "notification_template SET subject = :subject, body = :body,"
                    + " updated_by = :by, updated_at = :at, version = version + 1"
                    + " WHERE id = :id AND version = :version")
            .param("subject", t.subject())
            .param("body", t.body())
            .param("by", t.updatedBy() == null ? null : t.updatedBy().value())
            .param("at", Sql.ts(t.updatedAt()))
            .param("id", t.id().value())
            .param("version", t.version())
            .update();
    if (updated > 0) {
      return;
    }
    boolean exists =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + T + "notification_template WHERE id = :id)")
            .param("id", t.id().value())
            .query(Boolean.class)
            .single();
    if (exists) {
      throw new OptimisticLockingFailureException(
          "template " + t.id().value() + " was changed concurrently");
    }
    jdbc.sql(
            "INSERT INTO "
                + T
                + "notification_template (id, template_key, channel, language, subject, body,"
                + " updated_by, updated_at, version) VALUES (:id, :k, :c, :l, :subject, :body,"
                + " :by, :at, 0)")
        .param("id", t.id().value())
        .param("k", t.key().value())
        .param("c", t.channel().name())
        .param("l", t.language().name())
        .param("subject", t.subject())
        .param("body", t.body())
        .param("by", t.updatedBy() == null ? null : t.updatedBy().value())
        .param("at", Sql.ts(t.updatedAt()))
        .update();
  }

  private static NotificationTemplate map(ResultSet rs, int row) throws SQLException {
    java.util.UUID by = Sql.uuid(rs, "updated_by");
    return NotificationTemplate.restore(
        new TemplateId(Sql.uuid(rs, "id")),
        new TemplateKey(rs.getString("template_key")),
        Channel.valueOf(rs.getString("channel")),
        Language.valueOf(rs.getString("language")),
        rs.getString("subject"),
        rs.getString("body"),
        by == null ? null : new UserAccountId(by),
        Sql.instant(rs, "updated_at"),
        rs.getLong("version"));
  }
}
