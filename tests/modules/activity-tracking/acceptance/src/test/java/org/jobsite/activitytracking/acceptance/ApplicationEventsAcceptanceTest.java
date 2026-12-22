package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertRecord;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.util.UUID;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.applicationtracking.contracts.events.CandidateHired;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — application events of BC-13 (#40, #41, #42), a built-later module whose frozen
 * contract records are the input: records, the APPLIED / SHORTLISTED / HIRED signals, and the
 * purged-application case (#41 without jobSeekerId, CX-09).
 */
@Tag("BC-10")
class ApplicationEventsAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private final JobSeekerId s = h.newSeeker();
  private final JobPostingId j = h.newJob();
  private final EmployerId e = h.newEmployer();
  private final UUID application = h.newId();

  @Test
  @DisplayName(
      "AC-BC10-01 #40 JobApplied(A, S, J, E) with consent: JOB_APPLIED (business), actor SEEKER S, target JOB_POSTING J, no subject; #37 APPLIED(S, J) weight 5.0")
  void applied() {
    h.consent(s, true);

    assertSuccess(h.deliver(new JobApplied(application, s, j, e)));

    ActivityRecord r = h.only(ActivityType.JOB_APPLIED);
    assertRecord(
        r,
        ActivityType.JOB_APPLIED,
        ActivityActorType.SEEKER,
        s.value(),
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(r.activityType().business()).isTrue();
    assertThat(h.signals())
        .extracting(
            BehaviorSignalRecorded::signalType,
            BehaviorSignalRecorded::jobPostingId,
            BehaviorSignalRecorded::weight)
        .containsExactly(tuple("APPLIED", j, 5.0));
  }

  @Test
  @DisplayName(
      "T-BC10-A04 AC-BC10-01 AC-BC10-04 consent true; JobApplied(A, S, J, E) then ApplicationStatusChanged(A, SUBMITTED -> SHORTLISTED, S, J, E): two records and two #37 in this order, APPLIED (5.0) then SHORTLISTED (4.0); the status record has actor EMPLOYER E, target APPLICATION A, subject S, details newStatus = SHORTLISTED")
  void appliedThenShortlisted() {
    h.consent(s, true);

    assertSuccess(h.deliver(new JobApplied(application, s, j, e)));
    assertSuccess(
        h.deliver(new ApplicationStatusChanged(application, "SUBMITTED", "SHORTLISTED", s, j, e)));

    assertThat(h.signals())
        .extracting(BehaviorSignalRecorded::signalType)
        .containsExactly("APPLIED", "SHORTLISTED");
    assertThat(h.signals().get(1).jobSeekerId()).isEqualTo(s);
    assertThat(h.signals().get(1).jobPostingId()).isEqualTo(j);
    assertThat(h.signals().get(1).weight()).isEqualTo(4.0);
    ActivityRecord status = h.only(ActivityType.APPLICATION_STATUS_CHANGED);
    assertRecord(
        status,
        ActivityType.APPLICATION_STATUS_CHANGED,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.APPLICATION,
        application.toString(),
        s.value());
    assertThat(status.details()).containsEntry("newStatus", "SHORTLISTED");
    assertThat(h.records.size()).as("consent #47 is not an activity").isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC10-U05 #41 with newStatus REJECTED (consent true): the record is stored with details newStatus = REJECTED, no #37; SHORTLISTED without consent: record, no #37")
  void otherStatusesAndNoConsent() {
    JobSeekerId noConsent = h.newSeeker();
    h.consent(s, true);

    assertSuccess(
        h.deliver(new ApplicationStatusChanged(application, "SUBMITTED", "REJECTED", s, j, e)));
    assertSuccess(
        h.deliver(
            new ApplicationStatusChanged(h.newId(), "SUBMITTED", "SHORTLISTED", noConsent, j, e)));

    assertThat(h.records.ofType(ActivityType.APPLICATION_STATUS_CHANGED)).hasSize(2);
    assertThat(
            h.records.ofType(ActivityType.APPLICATION_STATUS_CHANGED).stream()
                .map(r -> r.details().get("newStatus")))
        .containsExactlyInAnyOrder("REJECTED", "SHORTLISTED");
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-A16 AC-BC10-16 CX-09 #41 ApplicationStatusChanged(A, SUBMITTED -> SHORTLISTED, jobSeekerId = null, J, E): Success, one APPLICATION_STATUS_CHANGED record with actor EMPLOYER E and no subject, no #37, no exception")
  void purgedApplicationRecordsOnlyTheEmployer() {
    assertSuccess(
        h.deliver(
            new ApplicationStatusChanged(application, "SUBMITTED", "SHORTLISTED", null, j, e)));

    ActivityRecord r = h.only(ActivityType.APPLICATION_STATUS_CHANGED);
    assertRecord(
        r,
        ActivityType.APPLICATION_STATUS_CHANGED,
        ActivityActorType.EMPLOYER,
        e.value(),
        TargetType.APPLICATION,
        application.toString(),
        null);
    assertThat(h.records.size()).isOne();
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-01 T-BC10-U06 #42 CandidateHired(A, S, J) with consent: CANDIDATE_HIRED (business), actor EMPLOYER with no actorId (not in the payload), target JOB_POSTING J, subject S; #37 HIRED(S, J) weight 8.0")
  void hired() {
    h.consent(s, true);
    EventEnvelope<CandidateHired> source =
        h.envelope(new CandidateHired(application, s, j, h.clock.instant()));

    assertSuccess(h.deliver(source));

    ActivityRecord r = h.only(ActivityType.CANDIDATE_HIRED);
    assertRecord(
        r,
        ActivityType.CANDIDATE_HIRED,
        ActivityActorType.EMPLOYER,
        null,
        TargetType.JOB_POSTING,
        j.value().toString(),
        s.value());
    assertThat(r.activityType().business()).isTrue();
    assertThat(h.signals())
        .containsExactly(new BehaviorSignalRecorded(s, "HIRED", j, 8.0, source.occurredAt()));
  }

  @Test
  @DisplayName(
      "AC-BC10-10 each BC-13 event delivered twice (same envelope) leaves one record and one signal")
  void duplicates() {
    h.consent(s, true);
    EventEnvelope<JobApplied> applied = h.envelope(new JobApplied(application, s, j, e));
    EventEnvelope<ApplicationStatusChanged> status =
        h.envelope(new ApplicationStatusChanged(application, "SUBMITTED", "SHORTLISTED", s, j, e));
    EventEnvelope<CandidateHired> hired =
        h.envelope(new CandidateHired(application, s, j, h.clock.instant()));

    for (int i = 0; i < 2; i++) {
      assertSuccess(h.deliver(applied));
      assertSuccess(h.deliver(status));
      assertSuccess(h.deliver(hired));
    }

    assertThat(h.records.size()).isEqualTo(3);
    assertThat(h.signals())
        .extracting(BehaviorSignalRecorded::signalType)
        .containsExactly("APPLIED", "SHORTLISTED", "HIRED");
  }
}
