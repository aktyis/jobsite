package org.jobsite.partnerintegration.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.jobsite.partnerintegration.domain.model.ImportRunStatus;
import org.jobsite.partnerintegration.domain.model.RowError;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link ImportRunRepository} on plain JDBC. {@code claimNext} takes the time from its argument
 * (never the database clock), reclaim first, with {@code FOR UPDATE SKIP LOCKED}.
 */
public final class JdbcImportRunRepository implements ImportRunRepository {

  private static final String RUN_COLUMNS =
      "id, partner_id, started_by, file_name, status, ignore_unchanged_hash, reclaim_count,"
          + " queued_at, started_at, finished_at, total_rows, accepted, rejected, unchanged";

  private final JdbcClient jdbc;

  public JdbcImportRunRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void create(ImportRun run, byte[] fileContent) {
    jdbc.sql(
            "INSERT INTO partner_integration.import_run (id, partner_id, started_by, file_name,"
                + " file_content, status, ignore_unchanged_hash, reclaim_count, queued_at,"
                + " total_rows) VALUES (:id, :p, :by, :name, :content, :status, :ignore, 0,"
                + " :queued, :total)")
        .param("id", run.id())
        .param("p", run.partnerId().value())
        .param("by", run.startedBy().value())
        .param("name", run.fileName())
        .param("content", fileContent)
        .param("status", run.status().name())
        .param("ignore", run.ignoreUnchangedHash())
        .param("queued", Timestamp.from(run.queuedAt()))
        .param("total", run.totalRows())
        .update();
  }

  @Override
  public Optional<ImportRun> find(PartnerId partnerId, UUID runId) {
    List<RowError> errors =
        jdbc.sql(
                "SELECT row_number, code, field, message FROM partner_integration.import_row_error"
                    + " WHERE import_run_id = :r ORDER BY row_number, code")
            .param("r", runId)
            .query((rs, n) ->
                new RowError(
                    rs.getInt("row_number"),
                    rs.getString("code"),
                    rs.getString("field"),
                    rs.getString("message")))
            .list();
    return jdbc.sql(
            "SELECT "
                + RUN_COLUMNS
                + " FROM partner_integration.import_run WHERE id = :r AND partner_id = :p")
        .param("r", runId)
        .param("p", partnerId.value())
        .query((rs, n) ->
            new ImportRun(
                rs.getObject("id", UUID.class),
                new PartnerId(rs.getObject("partner_id", UUID.class)),
                new UserAccountId(rs.getObject("started_by", UUID.class)),
                rs.getString("file_name"),
                ImportRunStatus.valueOf(rs.getString("status")),
                rs.getBoolean("ignore_unchanged_hash"),
                rs.getInt("reclaim_count"),
                instant(rs.getTimestamp("queued_at")),
                instant(rs.getTimestamp("started_at")),
                instant(rs.getTimestamp("finished_at")),
                rs.getInt("total_rows"),
                rs.getInt("accepted"),
                rs.getInt("rejected"),
                rs.getInt("unchanged"),
                errors))
        .optional();
  }

  @Override
  public Optional<ClaimedImportRun> claimNext(Instant now, Duration stuckAfter) {
    Optional<ClaimedImportRun> stale =
        jdbc.sql(
                "SELECT id, partner_id, file_name, file_content, ignore_unchanged_hash"
                    + " FROM partner_integration.import_run WHERE status = 'RUNNING'"
                    + " AND started_at < :cutoff ORDER BY started_at, queued_at, id"
                    + " LIMIT 1 FOR UPDATE SKIP LOCKED")
            .param("cutoff", Timestamp.from(now.minus(stuckAfter)))
            .query((rs, n) -> claimed(rs, true))
            .optional();
    if (stale.isPresent()) {
      UUID id = stale.get().id();
      jdbc.sql("DELETE FROM partner_integration.import_row_error WHERE import_run_id = :r")
          .param("r", id)
          .update();
      jdbc.sql(
              "UPDATE partner_integration.import_run SET accepted = 0, rejected = 0,"
                  + " unchanged = 0, reclaim_count = reclaim_count + 1, started_at = :now"
                  + " WHERE id = :r")
          .param("now", Timestamp.from(now))
          .param("r", id)
          .update();
      return stale;
    }
    Optional<ClaimedImportRun> queued =
        jdbc.sql(
                "SELECT r.id, r.partner_id, r.file_name, r.file_content, r.ignore_unchanged_hash"
                    + " FROM partner_integration.import_run r WHERE r.status = 'QUEUED'"
                    + " AND NOT EXISTS (SELECT 1 FROM partner_integration.import_run x"
                    + " WHERE x.partner_id = r.partner_id AND x.status = 'RUNNING')"
                    + " ORDER BY r.queued_at, r.id LIMIT 1 FOR UPDATE OF r SKIP LOCKED")
            .query((rs, n) -> claimed(rs, false))
            .optional();
    queued.ifPresent(c ->
        jdbc.sql(
                "UPDATE partner_integration.import_run SET status = 'RUNNING',"
                    + " started_at = :now WHERE id = :r")
            .param("now", Timestamp.from(now))
            .param("r", c.id())
            .update());
    return queued;
  }

  private static ClaimedImportRun claimed(java.sql.ResultSet rs, boolean reclaimed)
      throws java.sql.SQLException {
    return new ClaimedImportRun(
        rs.getObject("id", UUID.class),
        new PartnerId(rs.getObject("partner_id", UUID.class)),
        rs.getString("file_name"),
        rs.getBytes("file_content"),
        rs.getBoolean("ignore_unchanged_hash"),
        reclaimed);
  }

  @Override
  public void recordRowError(UUID runId, RowError error) {
    jdbc.sql(
            "INSERT INTO partner_integration.import_row_error (import_run_id, row_number, code,"
                + " field, message) VALUES (:r, :n, :c, :f, :m)"
                + " ON CONFLICT (import_run_id, row_number, code) DO UPDATE SET"
                + " field = EXCLUDED.field, message = EXCLUDED.message")
        .param("r", runId)
        .param("n", error.rowNumber())
        .param("c", error.code())
        .param("f", error.field())
        .param("m", error.message())
        .update();
  }

  @Override
  public void complete(
      UUID runId, int totalRows, int accepted, int rejected, int unchanged, Instant finishedAt) {
    jdbc.sql(
            "UPDATE partner_integration.import_run SET status = 'COMPLETED', file_content = NULL,"
                + " total_rows = :total, accepted = :a, rejected = :rej, unchanged = :u,"
                + " finished_at = :at WHERE id = :r")
        .param("total", totalRows)
        .param("a", accepted)
        .param("rej", rejected)
        .param("u", unchanged)
        .param("at", Timestamp.from(finishedAt))
        .param("r", runId)
        .update();
  }

  @Override
  public void fail(UUID runId, Instant finishedAt) {
    jdbc.sql(
            "UPDATE partner_integration.import_run SET status = 'FAILED', file_content = NULL,"
                + " finished_at = :at WHERE id = :r")
        .param("at", Timestamp.from(finishedAt))
        .param("r", runId)
        .update();
  }

  private static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }
}
