package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.repository.JobQualificationRequirementRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Qualification requirements by job; saves are optimistic (version column). */
public final class JdbcJobQualificationRequirementRepository
    implements JobQualificationRequirementRepository {

  private final JdbcClient jdbc;

  public JdbcJobQualificationRequirementRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<JobQualificationRequirement> findById(JobPostingId job) {
    return jdbc.sql(
            "SELECT employer_id, min_education_code, min_education_rank, min_years_experience,"
                + " updated_at, updated_by, version FROM "
                + T
                + "job_qualification_requirement WHERE job_posting_id = :j")
        .param("j", job.value())
        .query((rs, n) -> {
          String code = rs.getString("min_education_code");
          Integer rank = Sql.intOrNull(rs, "min_education_rank");
          UUID by = Sql.uuid(rs, "updated_by");
          return JobQualificationRequirement.restore(
              job,
              new EmployerId(Sql.uuid(rs, "employer_id")),
              code == null || rank == null ? null : new EducationLevel(code, rank),
              Sql.intOrNull(rs, "min_years_experience"),
              skills(job),
              Sql.instant(rs, "updated_at"),
              by == null ? null : new UserAccountId(by),
              rs.getLong("version"));
        })
        .optional();
  }

  @Override
  public void save(JobQualificationRequirement r) {
    EducationLevel edu = r.minEducationLevel();
    int changed =
        jdbc.sql(
                "INSERT INTO "
                    + T
                    + "job_qualification_requirement AS t (job_posting_id, employer_id,"
                    + " min_education_code, min_education_rank, min_years_experience, updated_at,"
                    + " updated_by, version) VALUES (:j, :e, :code, :rank, :years, :at, :by,"
                    + " :expected) ON CONFLICT (job_posting_id) DO UPDATE SET"
                    + " min_education_code = EXCLUDED.min_education_code, min_education_rank ="
                    + " EXCLUDED.min_education_rank, min_years_experience ="
                    + " EXCLUDED.min_years_experience, updated_at = EXCLUDED.updated_at,"
                    + " updated_by = EXCLUDED.updated_by, version = t.version + 1"
                    + " WHERE t.version = :expected")
            .param("j", r.id().value())
            .param("e", r.employerId().value())
            .param("code", edu == null ? null : edu.code(), java.sql.Types.VARCHAR)
            .param("rank", edu == null ? null : edu.rank(), java.sql.Types.INTEGER)
            .param("years", r.minYearsExperience(), java.sql.Types.INTEGER)
            .param("at", Sql.ts(r.updatedAt() == null ? java.time.Instant.EPOCH : r.updatedAt()))
            .param("by", r.updatedBy() == null ? new UUID(0, 0) : r.updatedBy().value())
            .param("expected", r.version())
            .update();
    if (changed == 0) {
      throw new OptimisticLockingFailureException(
          "qualification requirement " + r.id().value() + " changed concurrently");
    }
    jdbc.sql("DELETE FROM " + T + "jqr_mandatory_skill WHERE job_posting_id = :j")
        .param("j", r.id().value())
        .update();
    for (SkillCode code : r.mandatorySkills()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "jqr_mandatory_skill (job_posting_id, skill_code) VALUES (:j, :c)")
          .param("j", r.id().value())
          .param("c", code.value())
          .update();
    }
  }

  private Set<SkillCode> skills(JobPostingId job) {
    return new HashSet<>(
        jdbc.sql("SELECT skill_code FROM " + T + "jqr_mandatory_skill WHERE job_posting_id = :j")
            .param("j", job.value())
            .query((rs, n) -> new SkillCode(rs.getString("skill_code")))
            .list());
  }
}
