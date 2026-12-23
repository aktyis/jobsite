package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.MatchOutcome;
import org.jobsite.matching.domain.repository.MatchOutcomeRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Outcome of a match: application and hire (a read model for match-quality measurement). */
public final class JdbcMatchOutcomeRepository implements MatchOutcomeRepository {

  private final JdbcClient jdbc;

  public JdbcMatchOutcomeRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<MatchOutcome> find(JobSeekerId seeker, JobPostingId job) {
    return jdbc.sql(
            "SELECT application_id, applied_at, hired_at, score_at_hire, policy_version_at_hire"
                + " FROM "
                + T
                + "match_outcome WHERE job_seeker_id = :s AND job_posting_id = :j")
        .param("s", seeker.value())
        .param("j", job.value())
        .query((rs, n) ->
            new MatchOutcome(
                seeker,
                job,
                Sql.uuid(rs, "application_id"),
                Sql.instant(rs, "applied_at"),
                Sql.instant(rs, "hired_at"),
                Sql.intOrNull(rs, "score_at_hire"),
                Sql.intOrNull(rs, "policy_version_at_hire")))
        .optional();
  }

  @Override
  public void save(MatchOutcome o) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "match_outcome (job_seeker_id, job_posting_id, application_id, applied_at,"
                + " hired_at, score_at_hire, policy_version_at_hire) VALUES (:s, :j, :app, :applied,"
                + " :hired, :score, :policy) ON CONFLICT (job_seeker_id, job_posting_id) DO UPDATE"
                + " SET application_id = EXCLUDED.application_id, applied_at = EXCLUDED.applied_at,"
                + " hired_at = EXCLUDED.hired_at, score_at_hire = EXCLUDED.score_at_hire,"
                + " policy_version_at_hire = EXCLUDED.policy_version_at_hire")
        .param("s", o.jobSeekerId().value())
        .param("j", o.jobPostingId().value())
        .param("app", o.applicationId())
        .param("applied", Sql.ts(o.appliedAt()))
        .param("hired", Sql.ts(o.hiredAt()))
        .param("score", o.scoreAtHire())
        .param("policy", o.policyVersionAtHire())
        .update();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "match_outcome WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .update();
  }
}
