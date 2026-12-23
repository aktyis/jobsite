package org.jobsite.notification.infrastructure.persistence;

import static org.jobsite.notification.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.DeletionConfirmation;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.domain.repository.DeletionConfirmationRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JDBC store of the deletion snapshots; the primary key is the dedupe of XR-36. */
public final class JdbcDeletionConfirmationRepository implements DeletionConfirmationRepository {

  private static final String COLUMNS =
      "job_seeker_id, email, preferred_language, requested_at, captured_at, request_delivery_id,"
          + " final_delivery_id, completed_at, erased_at, version";

  private final JdbcClient jdbc;

  public JdbcDeletionConfirmationRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<DeletionConfirmation> findById(JobSeekerId id) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "pending_deletion_confirmation WHERE job_seeker_id = :id")
        .param("id", id.value())
        .query(JdbcDeletionConfirmationRepository::map)
        .optional();
  }

  @Override
  public boolean insertIfAbsent(DeletionConfirmation c) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "pending_deletion_confirmation (job_seeker_id, email, preferred_language,"
                    + " requested_at, captured_at, request_delivery_id, final_delivery_id,"
                    + " completed_at, erased_at, version) VALUES (:id, :email, :lang, :req, :cap,"
                    + " :reqd, :fin, :comp, :erased, 0) ON CONFLICT (job_seeker_id) DO NOTHING")
            .param("id", c.jobSeekerId().value())
            .param("email", c.email())
            .param("lang", c.preferredLanguage() == null ? null : c.preferredLanguage().name())
            .param("req", Sql.ts(c.requestedAt()))
            .param("cap", Sql.ts(c.capturedAt()))
            .param("reqd", c.requestDeliveryId() == null ? null : c.requestDeliveryId().value())
            .param("fin", c.finalDeliveryId() == null ? null : c.finalDeliveryId().value())
            .param("comp", Sql.ts(c.completedAt()))
            .param("erased", Sql.ts(c.erasedAt()))
            .update()
        > 0;
  }

  @Override
  public void save(DeletionConfirmation c) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "pending_deletion_confirmation SET email = :email, preferred_language = :lang,"
                    + " request_delivery_id = :reqd, final_delivery_id = :fin, completed_at = :comp,"
                    + " erased_at = :erased, version = version + 1"
                    + " WHERE job_seeker_id = :id AND version = :v")
            .param("email", c.email())
            .param("lang", c.preferredLanguage() == null ? null : c.preferredLanguage().name())
            .param("reqd", c.requestDeliveryId() == null ? null : c.requestDeliveryId().value())
            .param("fin", c.finalDeliveryId() == null ? null : c.finalDeliveryId().value())
            .param("comp", Sql.ts(c.completedAt()))
            .param("erased", Sql.ts(c.erasedAt()))
            .param("id", c.jobSeekerId().value())
            .param("v", c.version())
            .update();
    if (updated == 0) {
      throw new OptimisticLockingFailureException(
          "deletion snapshot of " + c.jobSeekerId().value() + " was changed concurrently");
    }
  }

  @Override
  public List<JobSeekerId> findSweepable(Instant capturedBefore) {
    return jdbc.sql(
            "SELECT job_seeker_id FROM "
                + T
                + "pending_deletion_confirmation WHERE erased_at IS NULL AND captured_at < :before"
                + " ORDER BY captured_at, job_seeker_id")
        .param("before", Sql.ts(capturedBefore))
        .query((rs, n) -> new JobSeekerId(Sql.uuid(rs, "job_seeker_id")))
        .list();
  }

  private static DeletionConfirmation map(ResultSet rs, int row) throws SQLException {
    UUID reqd = Sql.uuid(rs, "request_delivery_id");
    UUID fin = Sql.uuid(rs, "final_delivery_id");
    String lang = rs.getString("preferred_language");
    return DeletionConfirmation.restore(
        new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
        rs.getString("email"),
        lang == null ? null : Language.valueOf(lang),
        Sql.instant(rs, "requested_at"),
        Sql.instant(rs, "captured_at"),
        reqd == null ? null : new DeliveryId(reqd),
        fin == null ? null : new DeliveryId(fin),
        Sql.instant(rs, "completed_at"),
        Sql.instant(rs, "erased_at"),
        rs.getLong("version"));
  }
}
