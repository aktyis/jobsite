package org.jobsite.backoffice.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The verification queue read model. */
public final class JdbcVerificationQueueRepository implements VerificationQueueRepository {

  private static final String COLUMNS =
      "employer_id, reason, state, enqueued_at, last_officer_id, last_action_at, sla_warned_at";
  private static final String OLDEST_FIRST = " ORDER BY enqueued_at, employer_id";

  private static final RowMapper<VerificationQueueEntry> MAPPER =
      (rs, n) -> {
        UUID officer = Sql.uuid(rs, "last_officer_id");
        return new VerificationQueueEntry(
            new EmployerId(Sql.uuid(rs, "employer_id")),
            rs.getString("reason"),
            QueueState.valueOf(rs.getString("state")),
            Sql.instant(rs, "enqueued_at"),
            officer == null ? null : new AdminId(officer),
            Sql.instant(rs, "last_action_at"),
            Sql.instant(rs, "sla_warned_at"));
      };

  private final JdbcClient jdbc;

  public JdbcVerificationQueueRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<VerificationQueueEntry> find(EmployerId employerId) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "verification_queue_entry WHERE employer_id = :id")
        .param("id", employerId.value())
        .query(MAPPER)
        .optional();
  }

  /** Upsert; the enqueue time and the SLA mark of an existing row are kept. */
  @Override
  public void save(VerificationQueueEntry e) {
    jdbc.sql(
            "INSERT INTO "
                + Sql.T
                + "verification_queue_entry (employer_id, reason, state, enqueued_at,"
                + " last_officer_id, last_action_at) VALUES (:id, :reason, :state, :enqueued,"
                + " :officer, :action) ON CONFLICT (employer_id) DO UPDATE SET state ="
                + " EXCLUDED.state, last_officer_id = EXCLUDED.last_officer_id, last_action_at ="
                + " EXCLUDED.last_action_at")
        .param("id", e.employerId().value())
        .param("reason", e.reason())
        .param("state", e.state().name())
        .param("enqueued", Sql.ts(e.enqueuedAt()))
        .param("officer", e.lastOfficerId() == null ? null : e.lastOfficerId().value())
        .param("action", Sql.ts(e.lastActionAt()))
        .update();
  }

  @Override
  public void delete(EmployerId employerId) {
    jdbc.sql("DELETE FROM " + Sql.T + "verification_queue_entry WHERE employer_id = :id")
        .param("id", employerId.value())
        .update();
  }

  @Override
  public PagedItems<VerificationQueueEntry> page(QueueState state, int page, int size) {
    String where = state == null ? "" : " WHERE state = :state";
    var count = jdbc.sql("SELECT count(*) FROM " + Sql.T + "verification_queue_entry" + where);
    var select =
        jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "verification_queue_entry"
                + where
                + OLDEST_FIRST
                + " LIMIT :limit OFFSET :offset");
    if (state != null) {
      count = count.param("state", state.name());
      select = select.param("state", state.name());
    }
    long total = count.query(Long.class).single();
    List<VerificationQueueEntry> items =
        select.param("limit", size).param("offset", (long) page * size).query(MAPPER).list();
    return new PagedItems<>(items, total);
  }

  @Override
  public Optional<VerificationQueueEntry> oldest() {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "verification_queue_entry"
                + OLDEST_FIRST
                + " LIMIT 1")
        .query(MAPPER)
        .optional();
  }

  @Override
  public List<VerificationQueueEntry> findUnwarned() {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "verification_queue_entry WHERE sla_warned_at IS NULL"
                + OLDEST_FIRST)
        .query(MAPPER)
        .list();
  }

  @Override
  public void markWarned(EmployerId employerId, Instant at) {
    jdbc.sql(
            "UPDATE "
                + Sql.T
                + "verification_queue_entry SET sla_warned_at = :at WHERE employer_id = :id")
        .param("at", Sql.ts(at))
        .param("id", employerId.value())
        .update();
  }
}
