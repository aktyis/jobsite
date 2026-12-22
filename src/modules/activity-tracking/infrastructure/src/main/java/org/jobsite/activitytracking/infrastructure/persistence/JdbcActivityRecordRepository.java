package org.jobsite.activitytracking.infrastructure.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link ActivityRecordRepository} on plain JDBC (P3-JDBC). Rows are insert-only; the only updates
 * are the seeker anonymisation and the deletes of the seeker and retention purges. All statements
 * run in the caller's transaction.
 */
public final class JdbcActivityRecordRepository implements ActivityRecordRepository {

  private static final List<String> BUSINESS =
      Arrays.stream(ActivityType.values()).filter(ActivityType::business).map(Enum::name).toList();

  private final JdbcClient jdbc;
  private final ObjectMapper json;

  public JdbcActivityRecordRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public boolean append(ActivityRecord r) {
    int inserted =
        jdbc.sql(
                "INSERT INTO activity_tracking.activity_record (id, actor_type, actor_id,"
                    + " guest_session_id, subject_seeker_id, activity_type, target_type, target_id,"
                    + " details, occurred_at, source_event_id, recorded_at, anonymized) VALUES"
                    + " (:id, :actorType, :actorId, :guest, :subject, :type, :targetType, :targetId,"
                    + " CAST(:details AS jsonb), :occurredAt, :source, :recordedAt, :anonymized)"
                    + " ON CONFLICT (source_event_id, occurred_at) DO NOTHING")
            .param("id", r.id().value())
            .param("actorType", r.actorType().name())
            .param("actorId", r.actorId())
            .param("guest", r.guestSessionId())
            .param("subject", r.subjectSeekerId())
            .param("type", r.activityType().name())
            .param("targetType", r.target() == null ? null : r.target().type().name())
            .param("targetId", r.target() == null ? null : r.target().id())
            .param("details", Json.write(json, r.details()))
            .param("occurredAt", Timestamp.from(r.occurredAt()))
            .param("source", r.sourceEventId())
            .param("recordedAt", Timestamp.from(r.recordedAt()))
            .param("anonymized", r.anonymized())
            .update();
    return inserted == 1;
  }

  @Override
  public Optional<ActivityActorType> findActorTypeOfActivation(UUID userAccountId) {
    return jdbc.sql(
            "SELECT actor_type FROM activity_tracking.activity_record WHERE activity_type ="
                + " 'USER_ACCOUNT_ACTIVATED' AND actor_id = :id ORDER BY occurred_at DESC LIMIT 1")
        .param("id", userAccountId)
        .query(String.class)
        .optional()
        .map(ActivityActorType::valueOf);
  }

  @Override
  public int deleteNonBusinessForSeeker(JobSeekerId seeker) {
    return jdbc.sql(
            "DELETE FROM activity_tracking.activity_record WHERE (actor_id = :s OR"
                + " subject_seeker_id = :s) AND activity_type NOT IN (:business)")
        .param("s", seeker.value())
        .param("business", BUSINESS)
        .update();
  }

  @Override
  public int anonymizeBusinessForSeeker(JobSeekerId seeker) {
    return jdbc.sql(
            "UPDATE activity_tracking.activity_record SET"
                + " actor_id = CASE WHEN actor_type = 'SEEKER' THEN NULL ELSE actor_id END,"
                + " subject_seeker_id = NULL,"
                + " target_id = CASE WHEN target_type = 'JOB_SEEKER' THEN NULL ELSE target_id END,"
                + " target_type = CASE WHEN target_type = 'JOB_SEEKER' THEN NULL ELSE target_type END,"
                + " anonymized = true"
                + " WHERE (actor_id = :s OR subject_seeker_id = :s) AND activity_type IN (:business)")
        .param("s", seeker.value())
        .param("business", BUSINESS)
        .update();
  }

  @Override
  public int deleteQueuedSignalsOfSeeker(JobSeekerId seeker) {
    return jdbc.sql(
            "DELETE FROM activity_tracking.outbox WHERE event_type = 'BehaviorSignalRecorded' AND"
                + " aggregate_id = :s")
        .param("s", seeker.value().toString())
        .update();
  }

  @Override
  public int deleteExpiredBatch(ActivityType type, Instant cutoff, int limit) {
    return jdbc.sql(
            "DELETE FROM activity_tracking.activity_record WHERE (id, occurred_at) IN (SELECT id,"
                + " occurred_at FROM activity_tracking.activity_record WHERE activity_type = :type"
                + " AND occurred_at < :cutoff ORDER BY occurred_at LIMIT :limit)")
        .param("type", type.name())
        .param("cutoff", Timestamp.from(cutoff))
        .param("limit", limit)
        .update();
  }
}
