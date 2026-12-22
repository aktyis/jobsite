package org.jobsite.activitytracking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityId;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.BehaviorSignal;
import org.jobsite.activitytracking.domain.model.MappedActivity;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.model.PurgeRunStatus;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.model.TargetRef;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ModelTest {

  private static final Instant OCCURRED = Instant.parse("2027-11-30T09:00:00Z");
  private static final Instant RECORDED = Instant.parse("2027-12-01T09:00:00Z");

  private static ActivityRecord record(MappedActivity m) {
    return ActivityRecord.from(
        m, new ActivityId(UUID.randomUUID()), UUID.randomUUID(), OCCURRED, RECORDED);
  }

  @Test
  @DisplayName(
      "T-BC10-U14 anonymize(): seeker actor id, subject and seeker target are removed, type, time and job target stay, anonymized = true")
  void anonymizeSeekerActor() {
    UUID seeker = Fixtures.SEEKER.value();
    ActivityRecord applied =
        record(
            new MappedActivity(
                ActivityActorType.SEEKER,
                seeker,
                null,
                null,
                ActivityType.JOB_APPLIED,
                new TargetRef(TargetType.JOB_POSTING, "job"),
                Map.of("k", "v"),
                null));
    ActivityRecord anon = applied.anonymize();
    assertThat(anon.actorId()).isNull();
    assertThat(anon.actorType()).isEqualTo(ActivityActorType.SEEKER);
    assertThat(anon.subjectSeekerId()).isNull();
    assertThat(anon.target()).isEqualTo(new TargetRef(TargetType.JOB_POSTING, "job"));
    assertThat(anon.activityType()).isEqualTo(ActivityType.JOB_APPLIED);
    assertThat(anon.occurredAt()).isEqualTo(OCCURRED);
    assertThat(anon.recordedAt()).isEqualTo(RECORDED);
    assertThat(anon.sourceEventId()).isEqualTo(applied.sourceEventId());
    assertThat(anon.id()).isEqualTo(applied.id());
    assertThat(anon.details()).containsEntry("k", "v");
    assertThat(anon.anonymized()).isTrue();
    assertThat(applied.anonymized()).isFalse();
    assertThat(applied.actorId()).as("the original is unchanged").isEqualTo(seeker);
  }

  @Test
  @DisplayName(
      "T-BC10-U14 anonymize() keeps an employer actor and removes subject and seeker target")
  void anonymizeSubject() {
    UUID employer = Fixtures.EMPLOYER.value();
    ActivityRecord pool =
        record(
            new MappedActivity(
                ActivityActorType.EMPLOYER,
                employer,
                null,
                Fixtures.SEEKER.value(),
                ActivityType.CANDIDATE_ADDED_TO_TALENT_POOL,
                new TargetRef(TargetType.JOB_SEEKER, Fixtures.SEEKER.value().toString()),
                Map.of(),
                null));
    ActivityRecord anon = pool.anonymize();
    assertThat(anon.actorId()).isEqualTo(employer);
    assertThat(anon.subjectSeekerId()).isNull();
    assertThat(anon.target()).isNull();
    assertThat(anon.anonymized()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC10-U15 INV-BC10-01 ActivityRecord has no mutators: all fields final, no setter or with-method")
  void immutable() {
    assertThat(
            Arrays.stream(ActivityRecord.class.getDeclaredFields())
                .filter(f -> !Modifier.isStatic(f.getModifiers())))
        .allMatch(f -> Modifier.isFinal(f.getModifiers()));
    assertThat(Arrays.stream(ActivityRecord.class.getMethods()).map(Method::getName))
        .noneMatch(n -> n.startsWith("set") || n.startsWith("with"));
    ActivityRecord r =
        record(
            new MappedActivity(
                ActivityActorType.GUEST,
                null,
                "s",
                null,
                ActivityType.JOB_VIEWED,
                null,
                Map.of("a", "b"),
                null));
    assertThatThrownBy(() -> r.details().put("c", "d"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  @DisplayName(
      "ActivityRecord.from keeps the source event's id and time and the clock's recording time")
  void fromMapped() {
    UUID source = UUID.randomUUID();
    ActivityId id = new ActivityId(UUID.randomUUID());
    ActivityRecord r =
        ActivityRecord.from(
            new MappedActivity(
                ActivityActorType.SYSTEM,
                null,
                null,
                null,
                ActivityType.PARTNER_ONBOARDED,
                null,
                null,
                null),
            id,
            source,
            OCCURRED,
            RECORDED);
    assertThat(r.id()).isEqualTo(id);
    assertThat(r.sourceEventId()).isEqualTo(source);
    assertThat(r.occurredAt()).isEqualTo(OCCURRED);
    assertThat(r.recordedAt()).isEqualTo(RECORDED);
    assertThat(r.anonymized()).isFalse();
    assertThat(r.details()).isEmpty();
  }

  @Test
  @DisplayName(
      "ActivityType has 19 values and exactly four business types; ActivityId and TargetRef validate")
  void types() {
    assertThat(ActivityType.values()).hasSize(19);
    assertThat(Arrays.stream(ActivityType.values()).filter(ActivityType::business))
        .containsExactlyInAnyOrder(
            ActivityType.JOB_PUBLISHED,
            ActivityType.MATCH_GENERATED,
            ActivityType.JOB_APPLIED,
            ActivityType.CANDIDATE_HIRED);
    assertThatThrownBy(() -> new ActivityId(null)).isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> new TargetRef(TargetType.JOB_POSTING, " "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new TargetRef(TargetType.JOB_POSTING, "x".repeat(65)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new TargetRef(TargetType.JOB_POSTING, "x".repeat(64)).id()).hasSize(64);
  }

  @Test
  @DisplayName("BehaviorSignal requires a finite weight")
  void signalWeightMustBeFinite() {
    assertThatThrownBy(() ->
            new BehaviorSignal(
                Fixtures.SEEKER,
                SignalType.SAVED,
                null,
                Double.POSITIVE_INFINITY,
                OCCURRED,
                UUID.randomUUID()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName(
      "INV-BC10-08 PurgeRun: start is RUNNING, complete and fail finish it, totals add up, the error is cut at 1000 characters")
  void purgeRun() {
    UUID id = UUID.randomUUID();
    PurgeRun started = PurgeRun.start(id, OCCURRED);
    assertThat(started.status()).isEqualTo(PurgeRunStatus.RUNNING);
    assertThat(started.finishedAt()).isNull();
    assertThat(started.totalDeleted()).isZero();
    Map<ActivityType, Long> counts = new EnumMap<>(ActivityType.class);
    counts.put(ActivityType.JOB_VIEWED, 2L);
    counts.put(ActivityType.JOB_SAVED, 3L);
    PurgeRun done = started.complete(RECORDED, counts);
    assertThat(done.status()).isEqualTo(PurgeRunStatus.COMPLETED);
    assertThat(done.finishedAt()).isEqualTo(RECORDED);
    assertThat(done.totalDeleted()).isEqualTo(5);
    assertThat(done.error()).isNull();
    assertThat(done.runId()).isEqualTo(id);
    assertThat(done.startedAt()).isEqualTo(OCCURRED);
    PurgeRun failed = started.fail(RECORDED, Map.of(), "x".repeat(2000));
    assertThat(failed.status()).isEqualTo(PurgeRunStatus.FAILED);
    assertThat(failed.error()).hasSize(1000);
    assertThat(started.fail(RECORDED, Map.of(), " ").error()).isNotBlank();
    assertThat(started.fail(RECORDED, null, null).error()).isNotBlank();
  }
}
