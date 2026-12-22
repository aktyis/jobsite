package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertRecord;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertSource;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.application.ActivityTrackingSettings;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — the worked slice #31 JobSaved -> #37 (package §14.1), the consent projection (#47) and
 * the idempotency of tracking (INV-BC10-02, 05, 09). Every input is the real contract record in an
 * envelope, delivered by handler name.
 */
@Tag("BC-10")
class TrackingCoreAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  @Test
  @DisplayName(
      "T-BC10-A01 AC-BC10-13 AC-BC10-04 consent S = true; JobSaved(S, J): one JOB_SAVED record (actor SEEKER S, target JOB_POSTING J, source id and time kept) and one #37 {S, SAVED, J, 3.0, occurredAt of the source} with aggregateId = S and causation = the source eventId")
  void savedJobWithConsentPublishesSignal() {
    JobSeekerId s = h.newSeeker();
    JobPostingId j = h.newJob();
    h.consent(s, true);
    h.clock.advance(Duration.ofMinutes(5));
    EventEnvelope<JobSaved> source = h.envelope(new JobSaved(s, j));
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.deliver(source));

    ActivityRecord r = h.only(ActivityType.JOB_SAVED);
    assertRecord(
        r,
        ActivityType.JOB_SAVED,
        ActivityActorType.SEEKER,
        s.value(),
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertSource(r, source);
    assertThat(r.recordedAt()).isEqualTo(h.clock.instant());
    assertThat(r.anonymized()).isFalse();
    assertThat(h.signals())
        .containsExactly(new BehaviorSignalRecorded(s, "SAVED", j, 3.0, source.occurredAt()));
    assertThat(h.signals().get(0).aggregateId()).isEqualTo(s.toString());
    assertThat(h.events.published()).hasSize(1);
    assertThat(h.events.published().get(0).context().causationId()).isEqualTo(source.eventId());
  }

  @Test
  @DisplayName(
      "T-BC10-A02 AC-BC10-05 no consent row for S: JobSaved(S, J) records the activity and publishes no #37 (INV-BC10-02, absent = false)")
  void noConsentNoSignal() {
    JobSeekerId s = h.newSeeker();

    assertSuccess(h.deliver(new JobSaved(s, h.newJob())));

    assertThat(h.only(ActivityType.JOB_SAVED).actorId()).isEqualTo(s.value());
    assertThat(h.signals()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-A05 AC-BC10-05 consent true, then #47 false (newer), then JobViewed(S): the view is recorded, no #37; a later #47 true switches signals on again")
  void consentWithdrawnStopsSignals() {
    JobSeekerId s = h.newSeeker();
    JobPostingId j = h.newJob();
    h.consent(s, true);
    h.clock.advance(Duration.ofMinutes(1));
    h.consent(s, false);
    h.clock.advance(Duration.ofMinutes(1));

    assertSuccess(h.deliver(new JobViewed(s, null, j)));

    assertThat(h.records.ofType(ActivityType.JOB_VIEWED)).hasSize(1);
    assertThat(h.signals()).isEmpty();

    h.clock.advance(Duration.ofMinutes(1));
    h.consent(s, true);
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(h.deliver(new JobViewed(s, null, j)));

    assertThat(h.records.ofType(ActivityType.JOB_VIEWED)).hasSize(2);
    assertThat(h.signals()).hasSize(1);
    assertThat(h.signals().get(0).signalType()).isEqualTo("VIEWED");
  }

  @Test
  @DisplayName(
      "T-BC10-U11 INV-BC10-09 consent true at 10:10, then #47 false with the older changedAt 10:05 delivered later: consent stays true (signal still published); a newer false wins")
  void staleConsentIsIgnored() {
    JobSeekerId s = h.newSeeker();
    Instant t = ActivityTrackingHarness.T0;
    assertSuccess(h.deliver(new BehaviorConsentChanged(s, true, t.plus(Duration.ofMinutes(10)))));
    assertSuccess(h.deliver(new BehaviorConsentChanged(s, false, t.plus(Duration.ofMinutes(5)))));

    assertThat(h.consents.find(s)).isPresent();
    assertThat(h.consents.find(s).get().consentGiven()).isTrue();
    assertThat(h.consents.find(s).get().changedAt()).isEqualTo(t.plus(Duration.ofMinutes(10)));
    assertSuccess(h.deliver(new JobSaved(s, h.newJob())));
    assertThat(h.signals()).hasSize(1);

    assertSuccess(h.deliver(new BehaviorConsentChanged(s, false, t.plus(Duration.ofMinutes(20)))));

    assertThat(h.consents.find(s).get().consentGiven()).isFalse();
    assertSuccess(h.deliver(new JobSaved(s, h.newJob())));
    assertThat(h.signals()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC10-U11 INV-BC10-09 consent true at T, then a different #47 false with the same changedAt T: equal is not newer, consent stays true")
  void equalChangedAtIsNotNewer() {
    JobSeekerId s = h.newSeeker();
    Instant t = ActivityTrackingHarness.T0.plus(Duration.ofMinutes(10));
    assertSuccess(h.deliver(new BehaviorConsentChanged(s, true, t)));
    assertSuccess(h.deliver(new BehaviorConsentChanged(s, false, t)));

    assertThat(h.consents.find(s).get().consentGiven()).isTrue();
    assertThat(h.consents.find(s).get().changedAt()).isEqualTo(t);
    assertSuccess(h.deliver(new JobSaved(s, h.newJob())));
    assertThat(h.signals()).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC10-05 INV-BC10-02 consent is per seeker: S consented, S2 did not; the same JobSaved by S2 publishes nothing")
  void consentIsPerSeeker() {
    JobSeekerId s = h.newSeeker();
    JobSeekerId other = h.newSeeker();
    JobPostingId j = h.newJob();
    h.consent(s, true);

    assertSuccess(h.deliver(new JobSaved(other, j)));
    assertThat(h.signals()).isEmpty();
    assertSuccess(h.deliver(new JobSaved(s, j)));

    assertThat(h.signals()).hasSize(1);
    assertThat(h.signals().get(0).jobSeekerId()).isEqualTo(s);
    assertThat(h.records.ofType(ActivityType.JOB_SAVED)).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC10-A03 AC-BC10-10 the same envelope (same eventId) delivered twice: one record, one #37, both deliveries Success (INV-BC10-05)")
  void sameEnvelopeTwice() {
    JobSeekerId s = h.newSeeker();
    h.consent(s, true);
    EventEnvelope<JobSaved> source = h.envelope(new JobSaved(s, h.newJob()));

    assertSuccess(h.deliver(source));
    assertSuccess(h.deliver(source));

    assertThat(h.records.ofType(ActivityType.JOB_SAVED)).hasSize(1);
    assertThat(h.signals()).hasSize(1);
    assertThat(h.events.events()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC10-A03 AC-BC10-10 two deliveries of one #47 (same eventId) apply one consent change; the consent row is neither duplicated nor flipped")
  void sameConsentEnvelopeTwice() {
    JobSeekerId s = h.newSeeker();
    EventEnvelope<BehaviorConsentChanged> on =
        h.envelope(new BehaviorConsentChanged(s, true, h.clock.instant()));

    assertSuccess(h.deliver(on));
    assertSuccess(h.deliver(on));

    assertThat(h.consents.size()).isOne();
    assertThat(h.consents.find(s).get().consentGiven()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC10-04 \"with the configured weight\": SignalWeightingPolicy of the settings is used (SAVED 3.5, VIEWED 1.5); defaults are VIEWED 1.0 and SAVED 3.0")
  void configuredWeightIsUsed() {
    ActivityTrackingSettings settings =
        new ActivityTrackingSettings(
            SignalWeightingPolicy.of(
                Map.of(
                    SignalType.VIEWED, 1.5,
                    SignalType.SEARCHED, 0.5,
                    SignalType.SAVED, 3.5,
                    SignalType.ADDED_TO_POOL, 4.0,
                    SignalType.SHORTLISTED, 4.0,
                    SignalType.APPLIED, 6.0,
                    SignalType.HIRED, 9.0,
                    SignalType.DISMISSED, -2.0)),
            RetentionPolicy.defaults(),
            ActivityTrackingSettings.defaults().purgeBatchSize());
    ActivityTrackingHarness custom = new ActivityTrackingHarness(settings);
    JobSeekerId s = custom.newSeeker();
    custom.consent(s, true);

    assertSuccess(custom.deliver(new JobSaved(s, custom.newJob())));
    assertSuccess(custom.deliver(new JobViewed(s, null, custom.newJob())));

    assertThat(custom.signals())
        .extracting(BehaviorSignalRecorded::weight)
        .containsExactly(3.5, 1.5);

    assertThat(SignalWeightingPolicy.defaults().weightOf(SignalType.VIEWED)).isEqualTo(1.0);
    assertThat(SignalWeightingPolicy.defaults().weightOf(SignalType.SAVED)).isEqualTo(3.0);
  }

  @Test
  @DisplayName(
      "AC-BC10-13 INV-BC10-11 #37 is built from the JobSeekerId / JobPostingId typed ids, weight is a double, occurredAt is the source's (not the handling time); partition key aggregateId = jobSeekerId")
  void signalContractShape() {
    JobSeekerId s = h.newSeeker();
    JobPostingId j = h.newJob();
    h.consent(s, true);
    Instant occurred = Instant.parse("2027-11-30T09:15:30Z");
    h.clock.set(occurred);
    EventEnvelope<JobViewed> source = h.envelope(new JobViewed(s, null, j));
    h.clock.set(ActivityTrackingHarness.T0.plus(Duration.ofHours(1)));

    assertSuccess(h.deliver(source));

    BehaviorSignalRecorded signal = h.signals().get(0);
    assertThat(signal.jobSeekerId()).isEqualTo(s);
    assertThat(signal.jobPostingId()).isEqualTo(j);
    assertThat(signal.weight()).isEqualTo(1.0);
    assertThat(signal.occurredAt()).isEqualTo(occurred);
    assertThat(h.only(ActivityType.JOB_VIEWED).recordedAt()).isEqualTo(h.clock.instant());
    assertThat(signal.aggregateId()).isEqualTo(s.toString());
  }
}
