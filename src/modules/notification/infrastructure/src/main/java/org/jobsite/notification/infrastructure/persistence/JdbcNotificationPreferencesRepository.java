package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationPreferences;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.SmsOptIn;
import org.jobsite.notification.domain.model.TypePreference;
import org.jobsite.notification.domain.repository.NotificationPreferencesRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC store of the preferences root and its per-type rows. A save updates the root by version;
 * when no root exists yet it inserts one. The per-type rows are replaced as a whole.
 */
public final class JdbcNotificationPreferencesRepository
    implements NotificationPreferencesRepository {

  private final JdbcClient jdbc;

  public JdbcNotificationPreferencesRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<NotificationPreferences> find(UserAccountId user) {
    record Root(boolean optedIn, Instant changedAt, long version) {}
    Optional<Root> root =
        jdbc.sql(
                "SELECT sms_opted_in, sms_changed_at, version FROM "
                    + T
                    + "notification_preferences WHERE user_account_id = :u")
            .param("u", user.value())
            .query((rs, n) ->
                new Root(
                    rs.getBoolean("sms_opted_in"),
                    Sql.instant(rs, "sms_changed_at"),
                    rs.getLong("version")))
            .optional();
    if (root.isEmpty()) {
      return Optional.empty();
    }
    Map<NotificationType, TypePreference> byType = new EnumMap<>(NotificationType.class);
    List<Object[]> rows =
        jdbc.sql(
                "SELECT notification_type, email_enabled, in_app_enabled, email_frequency FROM "
                    + T
                    + "notification_preference WHERE user_account_id = :u")
            .param("u", user.value())
            .query((rs, n) ->
                new Object[] {
                  rs.getString("notification_type"),
                  rs.getBoolean("email_enabled"),
                  rs.getBoolean("in_app_enabled"),
                  rs.getString("email_frequency")
                })
            .list();
    for (Object[] r : rows) {
      byType.put(
          NotificationType.valueOf((String) r[0]),
          new TypePreference(
              (Boolean) r[1], (Boolean) r[2], EmailFrequency.valueOf((String) r[3])));
    }
    return Optional.of(
        NotificationPreferences.restore(
            user,
            byType,
            new SmsOptIn(root.get().optedIn(), root.get().changedAt()),
            root.get().version()));
  }

  @Override
  public void save(NotificationPreferences p) {
    UserAccountId user = p.userAccountId();
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "notification_preferences SET sms_opted_in = :opt, sms_changed_at = :at,"
                    + " version = version + 1 WHERE user_account_id = :u AND version = :v")
            .param("opt", p.smsOptIn().optedIn())
            .param("at", Sql.ts(p.smsOptIn().changedAt()))
            .param("u", user.value())
            .param("v", p.version())
            .update();
    if (updated == 0) {
      int inserted =
          jdbc.sql(
                  "INSERT INTO "
                      + T
                      + "notification_preferences (user_account_id, sms_opted_in, sms_changed_at,"
                      + " version) VALUES (:u, :opt, :at, 0) ON CONFLICT (user_account_id) DO NOTHING")
              .param("u", user.value())
              .param("opt", p.smsOptIn().optedIn())
              .param("at", Sql.ts(p.smsOptIn().changedAt()))
              .update();
      if (inserted == 0) {
        throw new OptimisticLockingFailureException(
            "preferences of " + user.value() + " were changed concurrently");
      }
    }
    jdbc.sql("DELETE FROM " + T + "notification_preference WHERE user_account_id = :u")
        .param("u", user.value())
        .update();
    for (Map.Entry<NotificationType, TypePreference> e : p.byType().entrySet()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "notification_preference (user_account_id, notification_type, email_enabled,"
                  + " in_app_enabled, email_frequency, updated_at) VALUES (:u, :t, :e, :i, :f,"
                  + " now())")
          .param("u", user.value())
          .param("t", e.getKey().name())
          .param("e", e.getValue().emailEnabled())
          .param("i", e.getValue().inAppEnabled())
          .param("f", e.getValue().emailFrequency().name())
          .update();
    }
  }

  @Override
  public void delete(UserAccountId user) {
    jdbc.sql("DELETE FROM " + T + "notification_preference WHERE user_account_id = :u")
        .param("u", user.value())
        .update();
    jdbc.sql("DELETE FROM " + T + "notification_preferences WHERE user_account_id = :u")
        .param("u", user.value())
        .update();
  }
}
