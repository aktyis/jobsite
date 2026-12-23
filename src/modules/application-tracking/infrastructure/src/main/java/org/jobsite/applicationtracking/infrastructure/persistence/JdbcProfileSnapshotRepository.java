package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotBody;
import org.jobsite.applicationtracking.domain.repository.ProfileSnapshotRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Snapshot bodies as jsonb: insert-only, deleted on purge (INV-BC13-04, 11). */
public final class JdbcProfileSnapshotRepository implements ProfileSnapshotRepository {

  private final JdbcClient jdbc;

  public JdbcProfileSnapshotRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void insert(
      UUID snapshotId,
      ApplicationId applicationId,
      String profileJson,
      long profileRevision,
      Instant capturedAt) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "profile_snapshot (id, application_id, profile_json, profile_revision,"
                + " captured_at) VALUES (:id, :application, CAST(:json AS jsonb), :revision,"
                + " :at)")
        .param("id", snapshotId)
        .param("application", applicationId.value())
        .param("json", profileJson)
        .param("revision", profileRevision)
        .param("at", Sql.ts(capturedAt))
        .update();
  }

  @Override
  public Optional<ProfileSnapshotBody> findByApplication(ApplicationId applicationId) {
    return jdbc.sql(
            "SELECT id, application_id, profile_json::text AS profile_json, profile_revision,"
                + " captured_at FROM "
                + T
                + "profile_snapshot WHERE application_id = :application")
        .param("application", applicationId.value())
        .query((rs, n) ->
            new ProfileSnapshotBody(
                Sql.uuid(rs, "id"),
                new ApplicationId(Sql.uuid(rs, "application_id")),
                rs.getString("profile_json"),
                rs.getLong("profile_revision"),
                Sql.instant(rs, "captured_at")))
        .optional();
  }

  @Override
  public int deleteByApplications(Collection<ApplicationId> applicationIds) {
    if (applicationIds.isEmpty()) {
      return 0;
    }
    List<UUID> ids = applicationIds.stream().map(ApplicationId::value).toList();
    return jdbc.sql("DELETE FROM " + T + "profile_snapshot WHERE application_id IN (:ids)")
        .param("ids", ids)
        .update();
  }
}
