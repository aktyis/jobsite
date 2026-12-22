package org.jobsite.jobposting.infrastructure.persistence;

import java.sql.Array;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@code retired_code_flag_task} (Q-BC07-P05), key (posting, taxonomy version). */
public final class JdbcRetiredCodeFlagTaskRepository implements RetiredCodeFlagTaskRepository {

  private final JdbcClient jdbc;

  public JdbcRetiredCodeFlagTaskRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void addIfAbsent(RetiredCodeFlagTask task) {
    jdbc.sql(
            "INSERT INTO job_posting.retired_code_flag_task (job_posting_id, taxonomy_version, skill_codes,"
                + " occupation_codes) VALUES (:p, :v, :skills, :occupations) ON CONFLICT DO NOTHING")
        .param("p", task.jobPostingId().value())
        .param("v", task.taxonomyVersion().value())
        .param("skills", task.skillCodes().toArray(String[]::new))
        .param("occupations", task.occupationCodes().toArray(String[]::new))
        .update();
  }

  @Override
  public List<RetiredCodeFlagTask> findBatch(int limit) {
    return jdbc.sql(
            "SELECT job_posting_id, taxonomy_version, skill_codes, occupation_codes"
                + " FROM job_posting.retired_code_flag_task ORDER BY created_at, job_posting_id LIMIT :limit")
        .param("limit", limit)
        .query(
            (rs, n) ->
                new RetiredCodeFlagTask(
                    new JobPostingId(rs.getObject(1, UUID.class)),
                    new TaxonomyVersion(rs.getLong(2)),
                    strings(rs.getArray(3)),
                    strings(rs.getArray(4))))
        .list();
  }

  @Override
  public void delete(JobPostingId jobPostingId, TaxonomyVersion taxonomyVersion) {
    jdbc.sql(
            "DELETE FROM job_posting.retired_code_flag_task WHERE job_posting_id = :p AND taxonomy_version = :v")
        .param("p", jobPostingId.value())
        .param("v", taxonomyVersion.value())
        .update();
  }

  private static Set<String> strings(Array array) throws SQLException {
    Set<String> out = new LinkedHashSet<>();
    if (array != null) {
      for (Object o : (Object[]) array.getArray()) {
        out.add((String) o);
      }
    }
    return out;
  }
}
