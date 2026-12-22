package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.ReasonType;
import org.jobsite.matching.domain.model.Recommendation;
import org.jobsite.matching.domain.model.RecommendationChannel;
import org.jobsite.matching.domain.model.RecommendationId;
import org.jobsite.matching.domain.model.RecommendationReason;
import org.jobsite.matching.domain.model.RecommendationState;
import org.jobsite.matching.domain.repository.RecommendationRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Recommendations; saves are optimistic (version column). */
public final class JdbcRecommendationRepository implements RecommendationRepository {

  private static final String COLUMNS =
      "id, job_seeker_id, job_posting_id, reason_type, top_criteria, channel, state,"
          + " match_score_at_issue, batch_week, issued_at, state_changed_at, version";
  private static final String OPEN = "state IN ('ISSUED', 'VIEWED')";

  private final JdbcClient jdbc;
  private final MatchingJson json;

  public JdbcRecommendationRepository(JdbcClient jdbc, MatchingJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Optional<Recommendation> findOpenInApp(JobSeekerId seeker, JobPostingId job) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "recommendation WHERE job_seeker_id = :s AND job_posting_id = :j AND channel ="
                + " 'IN_APP' AND "
                + OPEN)
        .param("s", seeker.value())
        .param("j", job.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<Recommendation> findOpenByPair(JobSeekerId seeker, JobPostingId job) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "recommendation WHERE job_seeker_id = :s AND job_posting_id = :j AND "
                + OPEN
                + " ORDER BY issued_at, id")
        .param("s", seeker.value())
        .param("j", job.value())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public Set<JobPostingId> findRecentlyRecommended(JobSeekerId seeker, LocalDate sinceWeek) {
    return new HashSet<>(
        jdbc.sql(
                "SELECT job_posting_id FROM "
                    + T
                    + "recommendation WHERE job_seeker_id = :s AND channel = 'WEEKLY_DIGEST' AND"
                    + " batch_week >= :since")
            .param("s", seeker.value())
            .param("since", sinceWeek)
            .query((rs, n) -> new JobPostingId(Sql.uuid(rs, "job_posting_id")))
            .list());
  }

  @Override
  public Set<JobPostingId> findDismissed(JobSeekerId seeker) {
    return new HashSet<>(
        jdbc.sql(
                "SELECT job_posting_id FROM "
                    + T
                    + "recommendation WHERE job_seeker_id = :s AND state = 'DISMISSED'")
            .param("s", seeker.value())
            .query((rs, n) -> new JobPostingId(Sql.uuid(rs, "job_posting_id")))
            .list());
  }

  @Override
  public void save(Recommendation r) {
    int changed =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "recommendation AS t ("
                    + COLUMNS
                    + ") VALUES (:id, :s, :j, :reason, CAST(:top AS jsonb), :channel, :state,"
                    + " :score, :week, :issued, :changed, :expected) ON CONFLICT (id) DO UPDATE"
                    + " SET state = EXCLUDED.state, state_changed_at = EXCLUDED.state_changed_at,"
                    + " version = t.version + 1 WHERE t.version = :expected")
            .param("id", r.id().value())
            .param("s", r.jobSeekerId().value())
            .param("j", r.jobPostingId().value())
            .param("reason", r.reason().type().name())
            .param("top", json.writeCriteria(r.reason().topCriteria()))
            .param("channel", r.channel().name())
            .param("state", r.state().name())
            .param("score", r.matchScoreAtIssue())
            .param("week", r.batchWeek(), java.sql.Types.DATE)
            .param("issued", Sql.ts(r.issuedAt()))
            .param("changed", Sql.ts(r.stateChangedAt()))
            .param("expected", r.version())
            .update();
    if (changed == 0) {
      throw new OptimisticLockingFailureException(
          "recommendation " + r.id().value() + " changed concurrently");
    }
  }

  @Override
  public void saveAll(Collection<Recommendation> recommendations) {
    for (Recommendation r : recommendations) {
      save(r);
    }
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "recommendation WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .update();
  }

  private Recommendation map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return Recommendation.restore(
        new RecommendationId(Sql.uuid(rs, "id")),
        new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
        new JobPostingId(Sql.uuid(rs, "job_posting_id")),
        new RecommendationReason(
            ReasonType.valueOf(rs.getString("reason_type")),
            json.readCriteria(rs.getString("top_criteria"))),
        RecommendationChannel.valueOf(rs.getString("channel")),
        RecommendationState.valueOf(rs.getString("state")),
        rs.getInt("match_score_at_issue"),
        Sql.date(rs, "batch_week"),
        Sql.instant(rs, "issued_at"),
        Sql.instant(rs, "state_changed_at"),
        rs.getLong("version"));
  }
}
