package org.jobsite.backoffice.infrastructure.persistence;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.backoffice.domain.model.SettingChange;
import org.jobsite.backoffice.domain.model.SettingConstraints;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.backoffice.domain.model.SettingValueType;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.backoffice.domain.repository.SystemSettingRepository;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** System settings with their append-only history; optimistic locking on {@code version}. */
public final class JdbcSystemSettingRepository implements SystemSettingRepository {

  private static final String COLUMNS =
      "setting_key, value_type, value, min_value, max_value, allowed_values, description_ar,"
          + " description_en, updated_at, updated_by, version";

  private final JdbcClient jdbc;

  public JdbcSystemSettingRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<SystemSetting> findByKey(SettingKey key) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM " + Sql.T + "system_setting WHERE setting_key = :key")
        .param("key", key.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<SystemSetting> findAll() {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + Sql.T + "system_setting ORDER BY setting_key")
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<SystemSetting> findByPrefix(String prefix) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "system_setting WHERE starts_with(setting_key, :prefix) ORDER BY setting_key")
        .param("prefix", prefix)
        .query((rs, n) -> map(rs))
        .list();
  }

  /**
   * Updates the row (version check) and appends the changes made since loading; inserts a setting
   * that does not exist yet.
   */
  @Override
  public void save(SystemSetting s) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + Sql.T
                    + "system_setting SET value = :value, updated_at = :at, updated_by = :by,"
                    + " version = version + 1 WHERE setting_key = :key AND version = :version")
            .param("value", s.value())
            .param("at", Sql.ts(s.updatedAt()))
            .param("by", s.updatedBy() == null ? null : s.updatedBy().value())
            .param("key", s.key().value())
            .param("version", s.version())
            .update();
    if (updated == 0) {
      boolean exists =
          jdbc.sql("SELECT count(*) FROM " + Sql.T + "system_setting WHERE setting_key = :key")
                  .param("key", s.key().value())
                  .query(Long.class)
                  .single()
              > 0;
      if (exists) {
        throw new OptimisticLockingFailureException(
            "system setting " + s.key().value() + " was changed concurrently");
      }
      insert(s);
    }
    for (SettingChange c : s.pendingChanges()) {
      jdbc.sql(
              "INSERT INTO "
                  + Sql.T
                  + "system_setting_change (id, setting_key, old_value, new_value, changed_by,"
                  + " reason, at) VALUES (gen_random_uuid(), :key, :old, :new, :by, :reason, :at)")
          .param("key", s.key().value())
          .param("old", c.oldValue())
          .param("new", c.newValue())
          .param("by", c.changedBy().value())
          .param("reason", c.reason())
          .param("at", Sql.ts(c.at()))
          .update();
    }
  }

  private void insert(SystemSetting s) {
    SettingConstraints c = s.constraints();
    jdbc.sql(
            "INSERT INTO "
                + Sql.T
                + "system_setting (setting_key, value_type, value, min_value, max_value,"
                + " allowed_values, description_ar, description_en, updated_at, updated_by,"
                + " version) VALUES (:key, :type, :value, :min, :max, :allowed::text[], :ar,"
                + " :en, :at, :by, 0)")
        .param("key", s.key().value())
        .param("type", s.valueType().name())
        .param("value", s.value())
        .param("min", c.min())
        .param("max", c.max())
        .param("allowed", Sql.textArray(c.allowedValues()))
        .param("ar", s.description().ar())
        .param("en", s.description().en())
        .param("at", Sql.ts(s.updatedAt()))
        .param("by", s.updatedBy() == null ? null : s.updatedBy().value())
        .update();
  }

  private SystemSetting map(java.sql.ResultSet rs) throws SQLException {
    SettingKey key = new SettingKey(rs.getString("setting_key"));
    Array allowed = rs.getArray("allowed_values");
    Set<String> allowedValues =
        allowed == null ? null : new HashSet<>(List.of((String[]) allowed.getArray()));
    BigDecimal min = rs.getBigDecimal("min_value");
    BigDecimal max = rs.getBigDecimal("max_value");
    java.util.UUID by = Sql.uuid(rs, "updated_by");
    return SystemSetting.rehydrate(
        key,
        SettingValueType.valueOf(rs.getString("value_type")),
        rs.getString("value"),
        new SettingConstraints(min, max, allowedValues),
        new LocalizedText(rs.getString("description_ar"), rs.getString("description_en")),
        Sql.instant(rs, "updated_at"),
        by == null ? null : new AdminId(by),
        history(key),
        rs.getLong("version"));
  }

  private List<SettingChange> history(SettingKey key) {
    return jdbc.sql(
            "SELECT old_value, new_value, changed_by, reason, at FROM "
                + Sql.T
                + "system_setting_change WHERE setting_key = :key ORDER BY at, id")
        .param("key", key.value())
        .query((rs, n) ->
            new SettingChange(
                rs.getString("old_value"),
                rs.getString("new_value"),
                new AdminId(Sql.uuid(rs, "changed_by")),
                rs.getString("reason"),
                Sql.instant(rs, "at")))
        .list();
  }
}
