package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.repository.SeekerAnalysisRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Plain-SQL repository of {@link SeekerAnalysis}: jsonb profile plus the code index. */
public final class JdbcSeekerAnalysisRepository implements SeekerAnalysisRepository {

  private final JdbcClient jdbc;
  private final ProfileJson json;

  public JdbcSeekerAnalysisRepository(JdbcClient jdbc, ObjectMapper mapper) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = new ProfileJson(Objects.requireNonNull(mapper, "mapper"));
  }

  @Override
  public Optional<SeekerAnalysis> findById(JobSeekerId id) {
    return jdbc.sql(
            "SELECT profile::text AS profile, profile_version, built_from_taxonomy_version,"
                + " built_from_profile_revision, excluded_items::text AS excluded, rebuilt_at,"
                + " version FROM "
                + T
                + "seeker_analysis WHERE job_seeker_id = :id")
        .param("id", id.value())
        .query((rs, n) ->
            SeekerAnalysis.restore(
                id,
                json.readSeeker(rs.getString("profile")),
                rs.getInt("profile_version"),
                new TaxonomyVersion(rs.getLong("built_from_taxonomy_version")),
                rs.getLong("built_from_profile_revision"),
                json.readExcluded(rs.getString("excluded")),
                Sql.instant(rs, "rebuilt_at"),
                rs.getLong("version")))
        .optional();
  }

  @Override
  public void save(SeekerAnalysis a) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "seeker_analysis SET profile = CAST(:profile AS jsonb), profile_version = :pv,"
                    + " built_from_taxonomy_version = :tv, built_from_profile_revision = :rev,"
                    + " excluded_items = CAST(:excluded AS jsonb), rebuilt_at = :at,"
                    + " version = version + 1 WHERE job_seeker_id = :id AND version = :expected")
            .param("profile", json.write(a.profile()))
            .param("pv", a.profileVersion())
            .param("tv", a.builtFromTaxonomyVersion().value())
            .param("rev", a.builtFromProfileRevision())
            .param("excluded", json.writeExcluded(a.excludedItems()))
            .param("at", Sql.ts(a.rebuiltAt()))
            .param("id", a.id().value())
            .param("expected", a.version())
            .update();
    if (updated == 0) {
      boolean exists =
          jdbc.sql("SELECT count(*) FROM " + T + "seeker_analysis WHERE job_seeker_id = :id")
                  .param("id", a.id().value())
                  .query(Long.class)
                  .single()
              > 0;
      if (exists) {
        throw new OptimisticLockingFailureException(
            "seeker_analysis of " + a.id() + " changed concurrently");
      }
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "seeker_analysis (job_seeker_id, profile, profile_version,"
                  + " built_from_taxonomy_version, built_from_profile_revision, excluded_items,"
                  + " rebuilt_at, version) VALUES (:id, CAST(:profile AS jsonb), :pv, :tv, :rev,"
                  + " CAST(:excluded AS jsonb), :at, 0)")
          .param("id", a.id().value())
          .param("profile", json.write(a.profile()))
          .param("pv", a.profileVersion())
          .param("tv", a.builtFromTaxonomyVersion().value())
          .param("rev", a.builtFromProfileRevision())
          .param("excluded", json.writeExcluded(a.excludedItems()))
          .param("at", Sql.ts(a.rebuiltAt()))
          .update();
    }
    CodeIndex.rewrite(jdbc, "seeker_analysis_code", "job_seeker_id", a.id().value(), a.usedCodes());
  }

  @Override
  public List<JobSeekerId> findUsingAnyCode(Set<TaxonomyCodeRef> codes) {
    return CodeIndex.findUsing(jdbc, "seeker_analysis_code", "job_seeker_id", codes).stream()
        .map(JobSeekerId::new)
        .toList();
  }

  @Override
  public int delete(JobSeekerId id) {
    return jdbc.sql("DELETE FROM " + T + "seeker_analysis WHERE job_seeker_id = :id")
        .param("id", id.value())
        .update();
  }
}
