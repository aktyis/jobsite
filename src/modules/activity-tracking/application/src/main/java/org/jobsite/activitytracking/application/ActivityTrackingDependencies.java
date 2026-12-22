package org.jobsite.activitytracking.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.activitytracking.application.command.QueuedSignalPurger;
import org.jobsite.activitytracking.domain.repository.ActivityRecordRepository;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.activitytracking.domain.repository.SeekerConsentRepository;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;

/** Everything the BC-10 handlers need (Foundations §5.6; seam TS-1). */
public record ActivityTrackingDependencies(
    ActivityRecordRepository records,
    SeekerConsentRepository consents,
    PurgedSeekerRepository purgedSeekers,
    PurgeRunRepository purgeRuns,
    ActivityReportRepository reports,
    ActivityTrackingSettings settings,
    Clock clock,
    IdGenerator ids,
    EventPublisher events,
    QueuedSignalPurger queuedSignals) {

  public ActivityTrackingDependencies {
    Objects.requireNonNull(records, "records");
    Objects.requireNonNull(consents, "consents");
    Objects.requireNonNull(purgedSeekers, "purgedSeekers");
    Objects.requireNonNull(purgeRuns, "purgeRuns");
    Objects.requireNonNull(reports, "reports");
    Objects.requireNonNull(settings, "settings");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
    Objects.requireNonNull(queuedSignals, "queuedSignals");
  }

  /** Deployment without an event queue to purge (in-memory publisher). */
  public ActivityTrackingDependencies(
      ActivityRecordRepository records,
      SeekerConsentRepository consents,
      PurgedSeekerRepository purgedSeekers,
      PurgeRunRepository purgeRuns,
      ActivityReportRepository reports,
      ActivityTrackingSettings settings,
      Clock clock,
      IdGenerator ids,
      EventPublisher events) {
    this(
        records,
        consents,
        purgedSeekers,
        purgeRuns,
        reports,
        settings,
        clock,
        ids,
        events,
        QueuedSignalPurger.noQueue());
  }
}
