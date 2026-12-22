package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.model.TalentPool;
import org.jobsite.matching.domain.model.TalentPoolMember;
import org.jobsite.matching.domain.repository.TalentPoolRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Talent pools by employer; saves are optimistic (version column). */
public final class JdbcTalentPoolRepository implements TalentPoolRepository {

  private final JdbcClient jdbc;

  public JdbcTalentPoolRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public TalentPool findById(EmployerId employer) {
    return jdbc.sql("SELECT version FROM " + T + "talent_pool WHERE employer_id = :e")
        .param("e", employer.value())
        .query(Long.class)
        .optional()
        .map(version -> load(employer, version))
        .orElseGet(() -> TalentPool.empty(employer));
  }

  @Override
  public List<TalentPool> findContaining(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT p.employer_id, p.version FROM "
                + T
                + "talent_pool p WHERE p.employer_id IN (SELECT employer_id FROM "
                + T
                + "talent_pool_member WHERE job_seeker_id = :s) ORDER BY p.employer_id")
        .param("s", seeker.value())
        .query((rs, n) -> load(new EmployerId(Sql.uuid(rs, "employer_id")), rs.getLong("version")))
        .list();
  }

  @Override
  public Optional<TalentPool> findFirstContaining(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT p.employer_id, p.version FROM "
                + T
                + "talent_pool p WHERE p.employer_id IN (SELECT employer_id FROM "
                + T
                + "talent_pool_member WHERE job_seeker_id = :s) ORDER BY p.employer_id LIMIT 1")
        .param("s", seeker.value())
        .query((rs, n) -> load(new EmployerId(Sql.uuid(rs, "employer_id")), rs.getLong("version")))
        .optional();
  }

  @Override
  public void save(TalentPool pool) {
    int changed =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "talent_pool AS t (employer_id, created_at, version) VALUES (:e, :now,"
                    + " :expected) ON CONFLICT (employer_id) DO UPDATE SET version ="
                    + " t.version + 1 WHERE t.version = :expected")
            .param("e", pool.id().value())
            .param("now", Sql.ts(java.time.Instant.now()))
            .param("expected", pool.version())
            .update();
    if (changed == 0) {
      throw new OptimisticLockingFailureException(
          "talent pool " + pool.id().value() + " changed concurrently");
    }
    jdbc.sql("DELETE FROM " + T + "talent_pool_member WHERE employer_id = :e")
        .param("e", pool.id().value())
        .update();
    for (TalentPoolMember m : pool.members()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "talent_pool_member (employer_id, job_seeker_id, added_at, added_by) VALUES"
                  + " (:e, :s, :at, :by)")
          .param("e", pool.id().value())
          .param("s", m.jobSeekerId().value())
          .param("at", Sql.ts(m.addedAt()))
          .param("by", m.addedBy().value())
          .update();
    }
  }

  private TalentPool load(EmployerId employer, long version) {
    List<TalentPoolMember> members =
        jdbc.sql(
                "SELECT job_seeker_id, added_at, added_by FROM "
                    + T
                    + "talent_pool_member WHERE employer_id = :e ORDER BY added_at,"
                    + " job_seeker_id")
            .param("e", employer.value())
            .query((rs, n) -> {
              UUID by = Sql.uuid(rs, "added_by");
              return new TalentPoolMember(
                  new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
                  Sql.instant(rs, "added_at"),
                  new UserAccountId(by));
            })
            .list();
    return TalentPool.restore(employer, members, version);
  }
}
