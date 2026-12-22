package org.jobsite.activitytracking.infrastructure.persistence;

import java.sql.Timestamp;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.SeekerConsent;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@link SeekerConsentRepository} on plain JDBC: one row per seeker, upsert. */
public final class JdbcSeekerConsentRepository implements SeekerConsentRepository {

  private final JdbcClient jdbc;

  public JdbcSeekerConsentRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<SeekerConsent> find(JobSeekerId id) {
    return jdbc.sql(
            "SELECT consent_given, changed_at, source_event_id FROM"
                + " activity_tracking.seeker_consent WHERE job_seeker_id = :id")
        .param("id", id.value())
        .query((rs, n) ->
            new SeekerConsent(
                id,
                rs.getBoolean("consent_given"),
                rs.getTimestamp("changed_at").toInstant(),
                rs.getObject("source_event_id", UUID.class)))
        .optional();
  }

  @Override
  public void save(SeekerConsent c) {
    jdbc.sql(
            "INSERT INTO activity_tracking.seeker_consent (job_seeker_id, consent_given,"
                + " changed_at, source_event_id) VALUES (:id, :given, :at, :source) ON CONFLICT"
                + " (job_seeker_id) DO UPDATE SET consent_given = EXCLUDED.consent_given,"
                + " changed_at = EXCLUDED.changed_at, source_event_id = EXCLUDED.source_event_id")
        .param("id", c.jobSeekerId().value())
        .param("given", c.consentGiven())
        .param("at", Timestamp.from(c.changedAt()))
        .param("source", c.sourceEventId())
        .update();
  }

  @Override
  public void delete(JobSeekerId id) {
    jdbc.sql("DELETE FROM activity_tracking.seeker_consent WHERE job_seeker_id = :id")
        .param("id", id.value())
        .update();
  }
}
