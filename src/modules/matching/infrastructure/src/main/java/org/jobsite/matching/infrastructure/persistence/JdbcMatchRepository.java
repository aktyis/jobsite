package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.ComputationStamp;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.repository.MatchRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Matches, one row per seeker and job; saves are optimistic (version column). */
public final class JdbcMatchRepository implements MatchRepository {

  private static final String COLUMNS =
      "job_seeker_id, job_posting_id, employer_id, overall_score, breakdown, fit_insight,"
          + " policy_version, seeker_profile_version, preference_revision, job_profile_version,"
          + " state, computed_at, version";

  private final JdbcClient jdbc;
  private final MatchingJson json;

  public JdbcMatchRepository(JdbcClient jdbc, MatchingJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Optional<Match> findById(MatchId id) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_seeker_id = :s AND job_posting_id = :j")
        .param("s", id.jobSeekerId().value())
        .param("j", id.jobPostingId().value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<Match> findBySeeker(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_seeker_id = :s ORDER BY job_posting_id")
        .param("s", seeker.value())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<Match> findByJob(JobPostingId job) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_posting_id = :j ORDER BY job_seeker_id")
        .param("j", job.value())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<Match> findAboveThresholdBySeeker(JobSeekerId seeker, int limit) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_seeker_id = :s AND state = 'ABOVE_THRESHOLD' ORDER BY"
                + " overall_score DESC, job_posting_id ASC LIMIT :limit")
        .param("s", seeker.value())
        .param("limit", limit)
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<Match> findAboveThresholdByJob(JobPostingId job, int offset, int limit) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_posting_id = :j AND state = 'ABOVE_THRESHOLD' ORDER BY"
                + " overall_score DESC, job_seeker_id ASC LIMIT :limit OFFSET :offset")
        .param("j", job.value())
        .param("limit", limit)
        .param("offset", offset)
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public Map<JobPostingId, Integer> findScores(JobSeekerId seeker, Collection<JobPostingId> jobs) {
    Map<JobPostingId, Integer> out = new HashMap<>();
    if (jobs.isEmpty()) {
      return out;
    }
    jdbc.sql(
            "SELECT job_posting_id, overall_score FROM "
                + T
                + "match WHERE job_seeker_id = :s AND state <> 'WITHDRAWN' AND job_posting_id IN"
                + " (:jobs)")
        .param("s", seeker.value())
        .param("jobs", jobs.stream().map(JobPostingId::value).toList())
        .query((rs, n) -> {
          out.put(new JobPostingId(Sql.uuid(rs, "job_posting_id")), rs.getInt("overall_score"));
          return null;
        })
        .list();
    return out;
  }

  @Override
  public List<Match> findBySeekerAndJobs(JobSeekerId seeker, Collection<JobPostingId> jobs) {
    if (jobs.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_seeker_id = :s AND job_posting_id IN (:jobs)")
        .param("s", seeker.value())
        .param("jobs", jobs.stream().map(JobPostingId::value).toList())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<Match> findByJobAndSeekers(JobPostingId job, Collection<JobSeekerId> seekers) {
    if (seekers.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "match WHERE job_posting_id = :j AND job_seeker_id IN (:seekers)")
        .param("j", job.value())
        .param("seekers", seekers.stream().map(JobSeekerId::value).toList())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public void saveAll(Collection<Match> matches) {
    for (Match m : matches) {
      save(m);
    }
  }

  /**
   * A new match (version 0) is inserted with stored version 1 and never updates an existing row: a
   * concurrent insert of the same pair makes this save fail optimistically, and the task retries
   * with the match re-read. Loaded matches always carry a stored version of 1 or more.
   */
  private void save(Match m) {
    ComputationStamp stamp = m.computedWith();
    int changed =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "match AS m ("
                    + COLUMNS
                    + ") VALUES (:s, :j, :employer, :overall, CAST(:breakdown AS jsonb),"
                    + " CAST(:insight AS jsonb), :pv, :spv, :rev, :jpv, :state, :at, :expected + 1)"
                    + " ON CONFLICT (job_seeker_id, job_posting_id) DO UPDATE SET employer_id ="
                    + " EXCLUDED.employer_id, overall_score = EXCLUDED.overall_score, breakdown ="
                    + " EXCLUDED.breakdown, fit_insight = EXCLUDED.fit_insight, policy_version ="
                    + " EXCLUDED.policy_version, seeker_profile_version ="
                    + " EXCLUDED.seeker_profile_version, preference_revision ="
                    + " EXCLUDED.preference_revision, job_profile_version ="
                    + " EXCLUDED.job_profile_version, state = EXCLUDED.state, computed_at ="
                    + " EXCLUDED.computed_at, version = m.version + 1 WHERE m.version ="
                    + " :expected AND :expected > 0")
            .param("s", m.id().jobSeekerId().value())
            .param("j", m.id().jobPostingId().value())
            .param(
                "employer",
                m.employerId() == null ? null : m.employerId().value(),
                java.sql.Types.OTHER)
            .param("overall", m.score().overall())
            .param("breakdown", json.write(m.score()))
            .param("insight", json.write(m.fitInsight()))
            .param("pv", stamp.policyVersion().value())
            .param("spv", stamp.seekerProfileVersion())
            .param("rev", stamp.preferenceRevision())
            .param("jpv", stamp.jobProfileVersion())
            .param("state", m.state().name())
            .param("at", Sql.ts(m.computedAt()))
            .param("expected", m.version())
            .update();
    if (changed == 0) {
      throw new OptimisticLockingFailureException(
          "match " + m.id().asKey() + " changed concurrently");
    }
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "match WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .update();
  }

  private Match map(java.sql.ResultSet rs) throws java.sql.SQLException {
    UUID employer = Sql.uuid(rs, "employer_id");
    return Match.restore(
        new MatchId(
            new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
            new JobPostingId(Sql.uuid(rs, "job_posting_id"))),
        employer == null ? null : new EmployerId(employer),
        json.readScore(rs.getInt("overall_score"), rs.getString("breakdown")),
        json.readInsight(rs.getString("fit_insight")),
        new ComputationStamp(
            new PolicyVersionNumber(rs.getInt("policy_version")),
            rs.getInt("seeker_profile_version"),
            rs.getInt("preference_revision"),
            rs.getInt("job_profile_version")),
        MatchState.valueOf(rs.getString("state")),
        Sql.instant(rs, "computed_at"),
        rs.getLong("version"));
  }
}
