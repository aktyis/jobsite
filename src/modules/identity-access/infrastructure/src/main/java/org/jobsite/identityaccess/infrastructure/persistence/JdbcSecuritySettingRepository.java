package org.jobsite.identityaccess.infrastructure.persistence;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.identityaccess.domain.repository.SecuritySettingRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JDBC implementation of {@link SecuritySettingRepository} (key/value table, seeded by V3). */
public class JdbcSecuritySettingRepository implements SecuritySettingRepository {

  private final JdbcClient jdbc;

  public JdbcSecuritySettingRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Map<String, String> findAll() {
    Map<String, String> all = new LinkedHashMap<>();
    jdbc.sql("SELECT setting_key, setting_value FROM identity_access.security_setting")
        .query((rs, n) -> {
          all.put(rs.getString(1), rs.getString(2));
          return null;
        })
        .list();
    return all;
  }

  @Override
  public void upsert(String key, String value, Instant updatedAt, UUID sourceEventId) {
    jdbc.sql(
            "INSERT INTO identity_access.security_setting (setting_key, setting_value, updated_at,"
                + " source_event_id) VALUES (:k, :v, :at, :src)"
                + " ON CONFLICT (setting_key) DO UPDATE SET setting_value = EXCLUDED.setting_value,"
                + " updated_at = EXCLUDED.updated_at, source_event_id = EXCLUDED.source_event_id")
        .param("k", key)
        .param("v", value)
        .param("at", Timestamp.from(updatedAt))
        .param("src", sourceEventId, Types.OTHER)
        .update();
  }
}
