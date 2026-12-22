package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.acceptance.support.EverySourceEvent;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * One event of each of the 19 mapped kinds through its handler (every handler name of slice plan
 * rule 4): the whole activity catalogue, the seven signal sources, the three non-sources, and
 * duplicate delivery of every one of them (AC-BC10-10, "each later slice adds one duplicate case").
 */
@Tag("BC-10")
class EverySourceEventAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private final JobSeekerId s = h.newSeeker();
  private final EmployerId e = h.newEmployer();
  private final JobPostingId j = h.newJob();
  private final UserAccountId recruiter = h.newAccount();

  private List<EventEnvelope<?>> envelopes() {
    return EverySourceEvent.all(h, s, e, j, recruiter, "Some Partner Org");
  }

  @Test
  @DisplayName(
      "AC-BC10-01 AC-BC10-02 P3-BC10-DEFAULTS ActivityType has exactly 19 values; the 19 consumed events create one record each, covering every value once; the business types are JOB_PUBLISHED, MATCH_GENERATED, JOB_APPLIED and CANDIDATE_HIRED")
  void everyEventOneRecord() {
    assertThat(ActivityType.values()).hasSize(19);
    h.consent(s, true);

    for (EventEnvelope<?> envelope : envelopes()) {
      assertSuccess(h.deliver(envelope));
    }

    assertThat(h.records.size()).isEqualTo(19);
    assertThat(h.all().stream().map(ActivityRecord::activityType))
        .containsExactlyInAnyOrder(ActivityType.values());
    Set<ActivityType> business =
        Set.of(
            ActivityType.JOB_PUBLISHED,
            ActivityType.MATCH_GENERATED,
            ActivityType.JOB_APPLIED,
            ActivityType.CANDIDATE_HIRED);
    assertThat(
            java.util.Arrays.stream(ActivityType.values())
                .filter(ActivityType::business)
                .collect(Collectors.toSet()))
        .isEqualTo(business);
  }

  @Test
  @DisplayName(
      "T-BC10-A13 AC-BC10-04 consent true: exactly seven of the 19 events publish #37 (SEARCHED, VIEWED, SAVED, ADDED_TO_POOL, APPLIED, SHORTLISTED, HIRED); #14, #48 and #52 never do; every signal belongs to S")
  void sevenSignalSources() {
    h.consent(s, true);

    for (EventEnvelope<?> envelope : envelopes()) {
      assertSuccess(h.deliver(envelope));
    }

    assertThat(h.signals())
        .extracting(BehaviorSignalRecorded::signalType)
        .containsExactlyElementsOf(EverySourceEvent.SIGNALS);
    assertThat(h.signals()).allSatisfy(x -> assertThat(x.jobSeekerId()).isEqualTo(s));
    assertThat(h.signals()).allSatisfy(x -> assertThat(x.aggregateId()).isEqualTo(s.toString()));
    assertThat(h.signals()).allSatisfy(x -> assertThat(Double.isFinite(x.weight())).isTrue());
  }

  @Test
  @DisplayName(
      "AC-BC10-05 without consent every one of the 19 events is still recorded and none publishes #37")
  void nothingWithoutConsent() {
    for (EventEnvelope<?> envelope : envelopes()) {
      assertSuccess(h.deliver(envelope));
    }

    assertThat(h.records.size()).isEqualTo(19);
    assertThat(h.signals()).isEmpty();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-10 every one of the 19 events delivered twice (same envelope): still 19 records and 7 signals, all deliveries Success")
  void duplicateDeliveryOfAnyEvent() {
    h.consent(s, true);
    List<EventEnvelope<?>> envelopes = envelopes();

    for (int pass = 0; pass < 2; pass++) {
      for (EventEnvelope<?> envelope : envelopes) {
        assertSuccess(h.deliver(envelope));
      }
    }

    assertThat(h.records.size()).isEqualTo(19);
    assertThat(h.signals()).hasSize(7);
    assertThat(h.events.events()).hasSize(7);
  }
}
