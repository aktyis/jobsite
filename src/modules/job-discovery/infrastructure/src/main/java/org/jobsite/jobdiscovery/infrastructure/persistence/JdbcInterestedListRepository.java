package org.jobsite.jobdiscovery.infrastructure.persistence;

import static org.jobsite.jobdiscovery.infrastructure.persistence.Sql.T;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.InterestedList;
import org.jobsite.jobdiscovery.domain.model.SavedJob;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Interested Lists. Writers of one seeker are serialised by the seeker advisory lock; the row
 * version only counts the changes.
 */
public final class JdbcInterestedListRepository implements InterestedListRepository {

  private final JdbcClient jdbc;

  public JdbcInterestedListRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<InterestedList> findById(JobSeekerId seeker) {
    var head =
        jdbc.sql(
                "SELECT created_at, version FROM "
                    + T
                    + "interested_list WHERE job_seeker_id = :id")
            .param("id", seeker.value())
            .query((rs, i) -> new Object[] {Sql.instant(rs, "created_at"), rs.getLong("version")})
            .optional();
    if (head.isEmpty()) {
      return Optional.empty();
    }
    List<SavedJob> jobs =
        jdbc.sql(
                "SELECT job_posting_id, saved_at FROM "
                    + T
                    + "saved_job WHERE job_seeker_id = :id ORDER BY saved_at, job_posting_id")
            .param("id", seeker.value())
            .query((rs, i) ->
                new SavedJob(
                    new JobPostingId(rs.getObject("job_posting_id", UUID.class)),
                    Sql.instant(rs, "saved_at")))
            .list();
    return Optional.of(
        InterestedList.rehydrate(
            seeker, (Long) head.get()[1], (java.time.Instant) head.get()[0], jobs));
  }

  @Override
  public void save(InterestedList list) {
    UUID id = list.jobSeekerId().value();
    jdbc.sql(
            "INSERT INTO "
                + T
                + "interested_list (job_seeker_id, created_at, version) VALUES (:id, :at, 0)"
                + " ON CONFLICT (job_seeker_id) DO UPDATE SET version = "
                + T
                + "interested_list.version + 1")
        .param("id", id)
        .param("at", Sql.ts(list.createdAt()))
        .update();
    List<UUID> kept = list.savedJobs().stream().map(s -> s.jobPostingId().value()).toList();
    if (kept.isEmpty()) {
      jdbc.sql("DELETE FROM " + T + "saved_job WHERE job_seeker_id = :id").param("id", id).update();
    } else {
      jdbc.sql(
              "DELETE FROM "
                  + T
                  + "saved_job WHERE job_seeker_id = :id AND job_posting_id NOT IN (:kept)")
          .param("id", id)
          .param("kept", kept)
          .update();
    }
    for (SavedJob s : list.savedJobs()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "saved_job (job_seeker_id, job_posting_id, saved_at) VALUES (:id, :j, :at)"
                  + " ON CONFLICT (job_seeker_id, job_posting_id) DO NOTHING")
          .param("id", id)
          .param("j", s.jobPostingId().value())
          .param("at", Sql.ts(s.savedAt()))
          .update();
    }
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    jdbc.sql("DELETE FROM " + T + "saved_job WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
    return jdbc.sql("DELETE FROM " + T + "interested_list WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
  }
}
