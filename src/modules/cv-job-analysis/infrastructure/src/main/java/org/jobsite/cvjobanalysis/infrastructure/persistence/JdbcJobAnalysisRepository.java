package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.JobAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.repository.JobAnalysisRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Plain-SQL repository of {@link JobAnalysis}: jsonb profile plus the code index. */
public final class JdbcJobAnalysisRepository implements JobAnalysisRepository {

  private final JdbcClient jdbc;
  private final ProfileJson json;

  public JdbcJobAnalysisRepository(JdbcClient jdbc, ObjectMapper mapper) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = new ProfileJson(Objects.requireNonNull(mapper, "mapper"));
  }

  @Override
  public Optional<JobAnalysis> findById(JobPostingId id) {
    return jdbc.sql(
            "SELECT employer_id, profile::text AS profile, profile_version,"
                + " built_from_taxonomy_version, source_fingerprint,"
                + " inferred_skill_codes::text AS inferred_skills, inferred_fields::text AS inferred_fields,"
                + " excluded_items::text AS excluded, rebuilt_at, version FROM "
                + T
                + "job_analysis WHERE job_posting_id = :id")
        .param("id", id.value())
        .query((rs, n) -> {
          UUID employer = rs.getObject("employer_id", UUID.class);
          return JobAnalysis.restore(
              id,
              employer == null ? null : new EmployerId(employer),
              json.readJob(rs.getString("profile")),
              rs.getInt("profile_version"),
              new TaxonomyVersion(rs.getLong("built_from_taxonomy_version")),
              rs.getString("source_fingerprint").strip(),
              json.readCodes(rs.getString("inferred_skills")),
              json.readInferred(rs.getString("inferred_fields")),
              json.readExcluded(rs.getString("excluded")),
              Sql.instant(rs, "rebuilt_at"),
              rs.getLong("version"));
        })
        .optional();
  }

  @Override
  public void save(JobAnalysis a) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "job_analysis SET employer_id = :employer, profile = CAST(:profile AS jsonb),"
                    + " profile_version = :pv, built_from_taxonomy_version = :tv,"
                    + " source_fingerprint = :fp, inferred_skill_codes = CAST(:skills AS jsonb),"
                    + " inferred_fields = CAST(:fields AS jsonb),"
                    + " excluded_items = CAST(:excluded AS jsonb), rebuilt_at = :at,"
                    + " version = version + 1 WHERE job_posting_id = :id AND version = :expected")
            .param("employer", a.employerId() == null ? null : a.employerId().value())
            .param("profile", json.write(a.profile()))
            .param("pv", a.profileVersion())
            .param("tv", a.builtFromTaxonomyVersion().value())
            .param("fp", a.sourceFingerprint())
            .param("skills", json.writeCodes(a.inferredSkillCodes()))
            .param("fields", json.writeInferred(a.inferredFields()))
            .param("excluded", json.writeExcluded(a.excludedItems()))
            .param("at", Sql.ts(a.rebuiltAt()))
            .param("id", a.id().value())
            .param("expected", a.version())
            .update();
    if (updated == 0) {
      boolean exists =
          jdbc.sql("SELECT count(*) FROM " + T + "job_analysis WHERE job_posting_id = :id")
                  .param("id", a.id().value())
                  .query(Long.class)
                  .single()
              > 0;
      if (exists) {
        throw new OptimisticLockingFailureException(
            "job_analysis of " + a.id() + " changed concurrently");
      }
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "job_analysis (job_posting_id, employer_id, profile, profile_version,"
                  + " built_from_taxonomy_version, source_fingerprint, inferred_skill_codes,"
                  + " inferred_fields, excluded_items, rebuilt_at, version) VALUES (:id,"
                  + " :employer, CAST(:profile AS jsonb), :pv, :tv, :fp, CAST(:skills AS jsonb),"
                  + " CAST(:fields AS jsonb), CAST(:excluded AS jsonb), :at, 0)")
          .param("id", a.id().value())
          .param("employer", a.employerId() == null ? null : a.employerId().value())
          .param("profile", json.write(a.profile()))
          .param("pv", a.profileVersion())
          .param("tv", a.builtFromTaxonomyVersion().value())
          .param("fp", a.sourceFingerprint())
          .param("skills", json.writeCodes(a.inferredSkillCodes()))
          .param("fields", json.writeInferred(a.inferredFields()))
          .param("excluded", json.writeExcluded(a.excludedItems()))
          .param("at", Sql.ts(a.rebuiltAt()))
          .update();
    }
    CodeIndex.rewrite(jdbc, "job_analysis_code", "job_posting_id", a.id().value(), a.usedCodes());
  }

  @Override
  public List<JobPostingId> findUsingAnyCode(Set<TaxonomyCodeRef> codes) {
    return CodeIndex.findUsing(jdbc, "job_analysis_code", "job_posting_id", codes).stream()
        .map(JobPostingId::new)
        .toList();
  }
}
