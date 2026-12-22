package org.jobsite.activitytracking.application.command;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityId;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.BehaviorSignal;
import org.jobsite.activitytracking.domain.model.MappedActivity;
import org.jobsite.activitytracking.domain.model.SignalCandidate;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.activitytracking.domain.policy.ActivityMapping;
import org.jobsite.activitytracking.domain.policy.ConsentPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.service.BehaviorSignalFactory;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * {@code TrackActivity} (package §10, slice plan rule 4), called by the subscribers inside the
 * inbox transaction: one record and at most one #37 in the same transaction. Logs carry ids, event
 * type and codes only, never keywords.
 */
public final class TrackActivityService {

  private static final System.Logger LOG = System.getLogger(TrackActivityService.class.getName());

  private final ActivityRecordRepository records;
  private final PurgedSeekerRepository purgedSeekers;
  private final ConsentPolicy consent;
  private final SignalWeightingPolicy weights;
  private final BehaviorSignalFactory signals = new BehaviorSignalFactory();
  private final Clock clock;
  private final IdGenerator ids;
  private final EventPublisher events;

  public TrackActivityService(
      ActivityRecordRepository records,
      PurgedSeekerRepository purgedSeekers,
      ConsentPolicy consent,
      SignalWeightingPolicy weights,
      Clock clock,
      IdGenerator ids,
      EventPublisher events) {
    this.records = Objects.requireNonNull(records, "records");
    this.purgedSeekers = Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    this.consent = Objects.requireNonNull(consent, "consent");
    this.weights = Objects.requireNonNull(weights, "weights");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.events = Objects.requireNonNull(events, "events");
  }

  /**
   * Records the activity of one source event.
   *
   * @return the new record's id; empty if the event was dropped (not an activity, actor purged,
   *     duplicate)
   */
  public Result<Optional<ActivityId>> track(
      SourceActivity source, UUID sourceEventId, Instant occurredAt) {
    SourceActivity src = withActivationLookup(source);
    Optional<MappedActivity> mapped = ActivityMapping.map(src);
    if (mapped.isEmpty()) {
      LOG.log(
          System.Logger.Level.WARNING,
          ActivityTrackingErrors.UNMAPPED_EVENT
              + " event="
              + src.eventType()
              + " id="
              + src.principalId());
      return Result.success(Optional.empty());
    }
    MappedActivity m = mapped.get();
    UUID actor = m.actorSeeker();
    UUID subject = m.subjectSeekerId();
    UUID locked = actor != null ? actor : subject;
    if (locked != null) {
      purgedSeekers.lockSeeker(new JobSeekerId(locked));
    }
    if (actor != null && purgedSeekers.exists(new JobSeekerId(actor))) {
      LOG.log(
          System.Logger.Level.DEBUG,
          "activity dropped, seeker purged event=" + src.eventType() + " id=" + actor);
      return Result.success(Optional.empty());
    }
    boolean subjectPurged = subject != null && purgedSeekers.exists(new JobSeekerId(subject));
    ActivityRecord record =
        ActivityRecord.from(
            m, new ActivityId(ids.newUuid()), sourceEventId, occurredAt, clock.instant());
    if (subjectPurged) {
      record = record.anonymize();
    }
    if (!records.append(record)) {
      LOG.log(
          System.Logger.Level.DEBUG,
          "activity duplicate event=" + src.eventType() + " id=" + sourceEventId);
      return Result.success(Optional.empty());
    }
    if (!subjectPurged) {
      publishSignal(m, occurredAt, sourceEventId);
    }
    return Result.success(Optional.of(record.id()));
  }

  private void publishSignal(MappedActivity mapped, Instant occurredAt, UUID sourceEventId) {
    Optional<SignalCandidate> candidate = mapped.candidate();
    if (candidate.isEmpty() || !consent.allows(candidate.get().seeker())) {
      return;
    }
    BehaviorSignal signal = signals.create(candidate.get(), weights, occurredAt, sourceEventId);
    events.publish(
        new BehaviorSignalRecorded(
            signal.jobSeekerId(),
            signal.signalType().name(),
            signal.jobPostingId(),
            signal.weight(),
            signal.occurredAt()));
  }

  /** #43: the actor type comes from the stored activation record, else SEEKER (Q-BC10-P13). */
  private SourceActivity withActivationLookup(SourceActivity source) {
    if (source instanceof SourceActivity.AccountLocked locked) {
      return locked.withActorType(
          records
              .findActorTypeOfActivation(locked.userAccountId())
              .orElse(ActivityActorType.SEEKER));
    }
    return source;
  }
}
