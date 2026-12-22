package org.jobsite.jobseekerprofile.infrastructure.persistence;

import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.instant;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.ts;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.uuid;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link RetiredSkillTaskRepository} on {@code retired_skill_task} (Q-BC04-PL-03), with the failed
 * attempt count and the next retry time of arch review S-3 (V4).
 */
public final class JdbcRetiredSkillTaskRepository implements RetiredSkillTaskRepository {

  private static final String T = "job_seeker_profile.";

  private final JdbcClient jdbc;
  private final ObjectMapper json;

  public JdbcRetiredSkillTaskRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  @Override
  public void addIfAbsent(RetiredSkillTask task) {
    ArrayNode codes = json.createArrayNode();
    task.skillCodes().stream().map(SkillCode::value).sorted().forEach(codes::add);
    String text;
    try {
      text = json.writeValueAsString(codes);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot write skill codes", e);
    }
    jdbc.sql(
            "INSERT INTO "
                + T
                + "retired_skill_task (job_seeker_id, taxonomy_version, skill_codes, created_at)"
                + " VALUES (:id, :version, CAST(:codes AS jsonb), :at)"
                + " ON CONFLICT (job_seeker_id, taxonomy_version) DO NOTHING")
        .param("id", task.jobSeekerId().value())
        .param("version", task.taxonomyVersion().value())
        .param("codes", text)
        .param("at", ts(task.createdAt()))
        .update();
  }

  @Override
  public List<RetiredSkillTask> findBatch(int limit) {
    return jdbc.sql(
            "SELECT * FROM "
                + T
                + "retired_skill_task ORDER BY created_at, job_seeker_id LIMIT :limit")
        .param("limit", limit)
        .query(this::task)
        .list();
  }

  @Override
  public List<RetiredSkillTask> findDue(int limit, Instant now) {
    return jdbc.sql(
            "SELECT * FROM "
                + T
                + "retired_skill_task WHERE next_attempt_at IS NULL OR next_attempt_at <= :now"
                + " ORDER BY created_at, job_seeker_id LIMIT :limit")
        .param("now", ts(now))
        .param("limit", limit)
        .query(this::task)
        .list();
  }

  @Override
  public int recordFailure(
      JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion, IntFunction<Instant> retryAt) {
    int attempts =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "retired_skill_task SET attempts = attempts + 1"
                    + " WHERE job_seeker_id = :id AND taxonomy_version = :version"
                    + " RETURNING attempts")
            .param("id", jobSeekerId.value())
            .param("version", taxonomyVersion.value())
            .query(Integer.class)
            .optional()
            .orElse(0);
    jdbc.sql(
            "UPDATE "
                + T
                + "retired_skill_task SET next_attempt_at = :at"
                + " WHERE job_seeker_id = :id AND taxonomy_version = :version")
        .param("at", ts(retryAt.apply(attempts)))
        .param("id", jobSeekerId.value())
        .param("version", taxonomyVersion.value())
        .update();
    return attempts;
  }

  @Override
  public void delete(JobSeekerId jobSeekerId, TaxonomyVersion taxonomyVersion) {
    jdbc.sql(
            "DELETE FROM "
                + T
                + "retired_skill_task WHERE job_seeker_id = :id AND taxonomy_version = :version")
        .param("id", jobSeekerId.value())
        .param("version", taxonomyVersion.value())
        .update();
  }

  private RetiredSkillTask task(ResultSet rs, int i) throws SQLException {
    Set<SkillCode> codes = new LinkedHashSet<>();
    try {
      json.readTree(rs.getString("skill_codes")).forEach(n -> codes.add(new SkillCode(n.asText())));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot read skill codes", e);
    }
    return new RetiredSkillTask(
        new JobSeekerId(uuid(rs, "job_seeker_id")),
        new TaxonomyVersion(rs.getLong("taxonomy_version")),
        codes,
        instant(rs, "created_at"));
  }
}
