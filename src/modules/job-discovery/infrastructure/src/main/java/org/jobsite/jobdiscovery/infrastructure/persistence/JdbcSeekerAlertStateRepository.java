package org.jobsite.jobdiscovery.infrastructure.persistence;

import static org.jobsite.jobdiscovery.infrastructure.persistence.Sql.T;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SeekerAlertState;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Alert state per seeker. The seeker advisory lock serialises writers. */
public final class JdbcSeekerAlertStateRepository implements SeekerAlertStateRepository {

  private final JdbcClient jdbc;

  public JdbcSeekerAlertStateRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<SeekerAlertState> findById(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT suspended, changed_at FROM "
                + T
                + "seeker_alert_state WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .query((rs, i) ->
            SeekerAlertState.rehydrate(
                seeker, 0L, rs.getBoolean("suspended"), Sql.instant(rs, "changed_at")))
        .optional();
  }

  @Override
  public boolean isSuspended(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM "
                + T
                + "seeker_alert_state WHERE job_seeker_id = :id AND suspended)")
        .param("id", seeker.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public void save(SeekerAlertState state) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "seeker_alert_state (job_seeker_id, suspended, changed_at)"
                + " VALUES (:id, :suspended, :at)"
                + " ON CONFLICT (job_seeker_id) DO UPDATE SET suspended = EXCLUDED.suspended,"
                + " changed_at = EXCLUDED.changed_at")
        .param("id", state.jobSeekerId().value())
        .param("suspended", state.suspended())
        .param("at", Sql.ts(state.changedAt()))
        .update();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "seeker_alert_state WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
  }
}
