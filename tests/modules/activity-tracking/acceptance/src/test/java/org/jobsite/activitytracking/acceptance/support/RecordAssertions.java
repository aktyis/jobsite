package org.jobsite.activitytracking.acceptance.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.contracts.EventEnvelope;

/** Readable assertions on stored {@link ActivityRecord}s (package §5.1, §5.4). */
public final class RecordAssertions {

  private RecordAssertions() {}

  /**
   * Type, actor, target and subject of a record. {@code targetType} null means "no target"; {@code
   * actorId} / {@code subject} null mean "none".
   */
  public static void assertRecord(
      ActivityRecord r,
      ActivityType type,
      ActivityActorType actor,
      UUID actorId,
      TargetType targetType,
      String targetId,
      UUID subject) {
    assertThat(r.activityType()).as("activityType").isEqualTo(type);
    assertThat(r.actorType()).as("actorType").isEqualTo(actor);
    assertThat(r.actorId()).as("actorId").isEqualTo(actorId);
    if (targetType == null) {
      assertThat(r.target()).as("target").isNull();
    } else {
      assertThat(r.target()).as("target").isNotNull();
      assertThat(r.target().type()).as("target type").isEqualTo(targetType);
      assertThat(r.target().id()).as("target id").isEqualTo(targetId);
    }
    assertThat(r.subjectSeekerId()).as("subjectSeekerId").isEqualTo(subject);
  }

  /** The record keeps the source envelope's id and time (package §5.1). */
  public static void assertSource(ActivityRecord r, EventEnvelope<?> source) {
    assertThat(r.sourceEventId()).as("sourceEventId").isEqualTo(source.eventId());
    assertThat(r.occurredAt()).as("occurredAt").isEqualTo(source.occurredAt());
  }
}
