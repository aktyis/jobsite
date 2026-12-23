package org.jobsite.jobdiscovery.infrastructure.persistence;

import static org.jobsite.jobdiscovery.infrastructure.persistence.Sql.T;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.AlertSetting;
import org.jobsite.jobdiscovery.domain.model.DuplicateSavedSearchNameException;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchName;
import org.jobsite.jobdiscovery.domain.model.StaleSavedSearchException;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Saved searches. {@link #save} is one statement: insert, or update guarded by the version (the
 * aggregate carries the new version, so the stored one must be one less); no row changed means a
 * concurrent edit ({@link StaleSavedSearchException}).
 */
public final class JdbcSavedSearchRepository implements SavedSearchRepository {

  private static final String COLUMNS =
      "id, owner_id, name, criteria::text AS criteria, alert_enabled, alert_delivery,"
          + " alerts_suspended, created_at, updated_at, version";

  private final JdbcClient jdbc;
  private final CriteriaJson json;
  private final RowMapper<SavedSearch> mapper;

  public JdbcSavedSearchRepository(JdbcClient jdbc, CriteriaJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
    this.mapper =
        (rs, i) ->
            SavedSearch.rehydrate(
                new SavedSearchId(rs.getObject("id", UUID.class)),
                rs.getLong("version"),
                new JobSeekerId(rs.getObject("owner_id", UUID.class)),
                new SavedSearchName(rs.getString("name")),
                json.read(rs.getString("criteria")),
                new AlertSetting(
                    rs.getBoolean("alert_enabled"),
                    AlertDelivery.valueOf(rs.getString("alert_delivery"))),
                rs.getBoolean("alerts_suspended"),
                Sql.instant(rs, "created_at"),
                Sql.instant(rs, "updated_at"));
  }

  @Override
  public Optional<SavedSearch> findById(SavedSearchId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + T + "saved_search WHERE id = :id")
        .param("id", id.value())
        .query(mapper)
        .optional();
  }

  @Override
  public List<SavedSearch> findByOwner(JobSeekerId owner) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "saved_search WHERE owner_id = :o ORDER BY created_at, name_normalized")
        .param("o", owner.value())
        .query(mapper)
        .list();
  }

  @Override
  public boolean nameTaken(JobSeekerId owner, String normalizedName, SavedSearchId except) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM "
                + T
                + "saved_search WHERE owner_id = :o AND name_normalized = :n"
                + " AND (CAST(:except AS uuid) IS NULL OR id <> CAST(:except AS uuid)))")
        .param("o", owner.value())
        .param("n", normalizedName)
        .param("except", except == null ? null : except.value(), java.sql.Types.OTHER)
        .query(Boolean.class)
        .single();
  }

  @Override
  public void save(SavedSearch s) {
    int changed;
    try {
      changed =
          jdbc.sql(
                  "INSERT INTO "
                      + T
                      + "saved_search (id, owner_id, name, name_normalized, criteria,"
                      + " alert_enabled, alert_delivery, alerts_suspended, created_at, updated_at,"
                      + " version) VALUES (:id, :owner, :name, :normalized, CAST(:criteria AS"
                      + " jsonb), :enabled, :delivery, :suspended, :created, :updated, :version)"
                      + " ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, name_normalized ="
                      + " EXCLUDED.name_normalized, criteria = EXCLUDED.criteria, alert_enabled ="
                      + " EXCLUDED.alert_enabled, alert_delivery = EXCLUDED.alert_delivery,"
                      + " updated_at = EXCLUDED.updated_at, version = EXCLUDED.version"
                      + " WHERE "
                      + T
                      + "saved_search.version = EXCLUDED.version - 1")
              .param("id", s.id().value())
              .param("owner", s.ownerId().value())
              .param("name", s.name().value())
              .param("normalized", s.name().normalized())
              .param("criteria", json.write(s.criteria()))
              .param("enabled", s.alert().enabled())
              .param("delivery", s.alert().delivery().name())
              .param("suspended", s.alertsSuspended())
              .param("created", Sql.ts(s.createdAt()))
              .param("updated", Sql.ts(s.updatedAt()))
              .param("version", s.version())
              .update();
    } catch (DataIntegrityViolationException e) {
      throw new DuplicateSavedSearchNameException(s.id());
    }
    if (changed == 0) {
      throw new StaleSavedSearchException(s.id());
    }
  }

  @Override
  public void delete(SavedSearchId id) {
    jdbc.sql("DELETE FROM " + T + "saved_search WHERE id = :id").param("id", id.value()).update();
  }

  @Override
  public int deleteByOwner(JobSeekerId owner) {
    return jdbc.sql("DELETE FROM " + T + "saved_search WHERE owner_id = :o")
        .param("o", owner.value())
        .update();
  }

  @Override
  public int setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended) {
    return jdbc.sql(
            "UPDATE "
                + T
                + "saved_search SET alerts_suspended = :s WHERE owner_id = :o"
                + " AND alerts_suspended <> :s")
        .param("s", suspended)
        .param("o", owner.value())
        .update();
  }

  @Override
  public List<SavedSearch> findPage(int offset, int limit) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM " + T + "saved_search ORDER BY id LIMIT :l OFFSET :o")
        .param("l", limit)
        .param("o", offset)
        .query(mapper)
        .list();
  }

  @Override
  public boolean existsByOwner(JobSeekerId owner) {
    return jdbc.sql("SELECT EXISTS (SELECT 1 FROM " + T + "saved_search WHERE owner_id = :o)")
        .param("o", owner.value())
        .query(Boolean.class)
        .single();
  }
}
