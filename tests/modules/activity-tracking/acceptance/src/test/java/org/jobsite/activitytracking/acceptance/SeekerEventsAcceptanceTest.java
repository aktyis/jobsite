package org.jobsite.activitytracking.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertRecord;
import static org.jobsite.activitytracking.acceptance.support.RecordAssertions.assertSource;
import static org.jobsite.activitytracking.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.jobsite.activitytracking.acceptance.support.ActivityTrackingHarness;
import org.jobsite.activitytracking.acceptance.support.LogCapture;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.contracts.events.CriteriaLocationPayload;
import org.jobsite.jobdiscovery.contracts.events.JobSearched;
import org.jobsite.jobdiscovery.contracts.events.JobViewed;
import org.jobsite.jobdiscovery.contracts.events.SearchCriteriaPayload;
import org.jobsite.jobdiscovery.contracts.events.SearchSaved;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — seeker-origin events of BC-04 (#1, #2, #48) and BC-12 (#29, #30, #32): record shape,
 * signals for consenting seekers, guests (G-XQ-32) and the privacy rules for search criteria
 * (Q-BC10-P11, INV-BC10-04). BC-12 is not built; its frozen contract records are the input.
 */
@Tag("BC-10")
class SeekerEventsAcceptanceTest {

  private final ActivityTrackingHarness h = new ActivityTrackingHarness();

  private static SearchCriteriaPayload keywords(String keywords) {
    return new SearchCriteriaPayload(
        keywords, null, null, null, null, null, null, null, null, null, null, null, null, null);
  }

  // ------------------------------------------------------------------ BC-04: #1, #2, #48

  @Test
  @DisplayName(
      "AC-BC10-01 #1 JobSeekerRegistered(S): one SEEKER_REGISTERED record, actor SEEKER S, no target, no subject; no #37 even with consent")
  void registered() {
    JobSeekerId s = h.newSeeker();
    h.consent(s, true);
    EventEnvelope<JobSeekerRegistered> source =
        h.envelope(new JobSeekerRegistered(s, Language.AR, h.clock.instant()));

    assertSuccess(h.deliver(source));

    ActivityRecord r = h.only(ActivityType.SEEKER_REGISTERED);
    assertRecord(
        r, ActivityType.SEEKER_REGISTERED, ActivityActorType.SEEKER, s.value(), null, null, null);
    assertSource(r, source);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-01 #2 OnboardingLevelCompleted(S, 3): ONBOARDING_LEVEL_COMPLETED, actor SEEKER S, target ONBOARDING_LEVEL \"3\", details level = 3")
  void onboardingLevel() {
    JobSeekerId s = h.newSeeker();

    assertSuccess(h.deliver(new OnboardingLevelCompleted(s, 3)));

    ActivityRecord r = h.only(ActivityType.ONBOARDING_LEVEL_COMPLETED);
    assertRecord(
        r,
        ActivityType.ONBOARDING_LEVEL_COMPLETED,
        ActivityActorType.SEEKER,
        s.value(),
        TargetType.ONBOARDING_LEVEL,
        "3",
        null);
    assertThat(r.details()).containsEntry("level", "3");
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-A14 AC-BC10-12 AC-BC10-15 #48 JobSeekerReactivated byAdmin=true (consent true): SEEKER_REACTIVATED, actor SYSTEM with no actorId, subject = S, details byAdmin = true; no #37. byAdmin=false: actor SEEKER S, no subject, byAdmin = false")
  void reactivated() {
    JobSeekerId admin = h.newSeeker();
    JobSeekerId self = h.newSeeker();
    h.consent(admin, true);
    h.consent(self, true);

    assertSuccess(h.deliver(new JobSeekerReactivated(admin, true, h.clock.instant())));
    assertSuccess(h.deliver(new JobSeekerReactivated(self, false, h.clock.instant())));

    List<ActivityRecord> rows = h.records.ofType(ActivityType.SEEKER_REACTIVATED);
    assertThat(rows).hasSize(2);
    ActivityRecord byAdmin =
        rows.stream().filter(r -> "true".equals(r.details().get("byAdmin"))).findFirst().get();
    ActivityRecord bySelf =
        rows.stream().filter(r -> "false".equals(r.details().get("byAdmin"))).findFirst().get();
    assertRecord(
        byAdmin,
        ActivityType.SEEKER_REACTIVATED,
        ActivityActorType.SYSTEM,
        null,
        null,
        null,
        admin.value());
    assertRecord(
        bySelf,
        ActivityType.SEEKER_REACTIVATED,
        ActivityActorType.SEEKER,
        self.value(),
        null,
        null,
        null);
    assertThat(h.signals()).isEmpty();
  }

  // ------------------------------------------------------------------ BC-12: #29 JobSearched

  @Test
  @DisplayName(
      "AC-BC10-01 AC-BC10-04 #29 JobSearched by seeker S (consent true, 7 results): JOB_SEARCHED, actor SEEKER S, no target; #37 SEARCHED with no posting and weight 0.5; details resultCount = 7 and the normalised keywords")
  void searchedBySeeker() {
    JobSeekerId s = h.newSeeker();
    h.consent(s, true);
    EventEnvelope<JobSearched> source = h.envelope(new JobSearched(s, null, keywords("Nurse"), 7));

    assertSuccess(h.deliver(source));

    ActivityRecord r = h.only(ActivityType.JOB_SEARCHED);
    assertRecord(
        r, ActivityType.JOB_SEARCHED, ActivityActorType.SEEKER, s.value(), null, null, null);
    assertThat(r.details()).containsEntry("resultCount", "7").containsEntry("keywords", "nurse");
    assertThat(h.signals()).hasSize(1);
    assertThat(h.signals().get(0).signalType()).isEqualTo("SEARCHED");
    assertThat(h.signals().get(0).jobPostingId()).isNull();
    assertThat(h.signals().get(0).weight()).isEqualTo(0.5);
    assertThat(h.signals().get(0).occurredAt()).isEqualTo(source.occurredAt());
  }

  @Test
  @DisplayName(
      "T-BC10-U03 AC-BC10-03 INV-BC10-04 keywords \"  Senior   NURSE ...\" of 150+ characters: stored lower-cased, whitespace collapsed, cut at 100 characters, through the subscriber")
  void keywordsAreNormalisedAndBounded() {
    JobSeekerId s = h.newSeeker();
    String raw = "  Senior   NURSE  " + "Intensive".repeat(20) + " tail";
    assertThat(raw.length()).isGreaterThan(150);
    String collapsed = raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    assertThat(collapsed.charAt(99)).isNotEqualTo(' ');
    String expected = collapsed.substring(0, 100);

    assertSuccess(h.deliver(new JobSearched(s, null, keywords(raw), 12)));

    String stored = h.only(ActivityType.JOB_SEARCHED).details().get("keywords");
    assertThat(stored).isEqualTo(expected).hasSize(100);
    assertThat(stored).startsWith("senior nurse intensive");
  }

  @Test
  @DisplayName(
      "Q-BC10-P11 AC-BC10-03 a full criteria payload: details keep resultCount, keywords and the code filters (skills, contractTypes, sectors, educationLevel, postedWithin, location codes), values joined by ',' and sorted; no salary, currency, dates, trainings or experience years")
  void criteriaFiltersAreCodesOnly() {
    JobSeekerId s = h.newSeeker();
    SearchCriteriaPayload criteria =
        new SearchCriteriaPayload(
            "accountant",
            List.of(new CriteriaLocationPayload("GOV-HBN", "LOC-DURA")),
            new BigDecimal("2750"),
            new BigDecimal("4310"),
            "NIS",
            Set.of("PART_TIME", "FULL_TIME"),
            "LAST_7_DAYS",
            LocalDate.parse("2031-08-17"),
            Set.of("SKILL-B", "SKILL-A"),
            "BACHELOR",
            Set.of("TRN-9917"),
            11,
            13,
            Set.of("SECTOR-2", "SECTOR-1"));

    assertSuccess(h.deliver(new JobSearched(s, null, criteria, 4)));

    ActivityRecord r = h.only(ActivityType.JOB_SEARCHED);
    assertThat(r.details())
        .containsEntry("resultCount", "4")
        .containsEntry("keywords", "accountant")
        .containsEntry("skills", "SKILL-A,SKILL-B")
        .containsEntry("contractTypes", "FULL_TIME,PART_TIME")
        .containsEntry("sectors", "SECTOR-1,SECTOR-2")
        .containsEntry("educationLevel", "BACHELOR")
        .containsEntry("postedWithin", "LAST_7_DAYS");
    assertThat(r.details().values()).anyMatch(v -> v.contains("GOV-HBN"));
    assertThat(r.details().values()).anyMatch(v -> v.contains("LOC-DURA"));
    assertThat(r.details().keySet()).noneMatch(k -> k.toLowerCase(Locale.ROOT).contains("salary"));
    assertThat(r.details().toString())
        .doesNotContain("2750")
        .doesNotContain("4310")
        .doesNotContain("NIS")
        .doesNotContain("2031-08-17")
        .doesNotContain("TRN-9917")
        .doesNotContain("11")
        .doesNotContain("13");
  }

  @Test
  @DisplayName(
      "AC-BC10-15 G-XQ-32 #29 JobSearched by a guest: JOB_SEARCHED, actor GUEST with the guestSessionId, no actorId, no #37; with neither seeker nor session (anonymous): actor GUEST with a null session, still Success (Q-BC10-P06)")
  void guestAndAnonymousSearch() {
    UUID session = h.newId();

    assertSuccess(h.deliver(new JobSearched(null, session, keywords("driver"), 2)));
    assertSuccess(h.deliver(new JobSearched(null, null, keywords("driver"), 3)));

    List<ActivityRecord> rows = h.records.ofType(ActivityType.JOB_SEARCHED);
    assertThat(rows).hasSize(2);
    ActivityRecord guest =
        rows.stream().filter(r -> r.guestSessionId() != null).findFirst().orElseThrow();
    ActivityRecord anonymous =
        rows.stream().filter(r -> r.guestSessionId() == null).findFirst().orElseThrow();
    assertRecord(guest, ActivityType.JOB_SEARCHED, ActivityActorType.GUEST, null, null, null, null);
    assertThat(guest.guestSessionId()).isEqualTo(session.toString());
    assertRecord(
        anonymous, ActivityType.JOB_SEARCHED, ActivityActorType.GUEST, null, null, null, null);
    assertThat(h.signals()).isEmpty();
  }

  // ------------------------------------------------------------------ BC-12: #30, #32

  @Test
  @DisplayName(
      "AC-BC10-01 AC-BC10-04 T-BC10-U01 #30 JobViewed by seeker S (consent true): JOB_VIEWED, actor SEEKER S, target JOB_POSTING J, #37 VIEWED(S, J) weight 1.0")
  void viewedBySeeker() {
    JobSeekerId s = h.newSeeker();
    JobPostingId j = h.newJob();
    h.consent(s, true);

    assertSuccess(h.deliver(new JobViewed(s, null, j)));

    assertRecord(
        h.only(ActivityType.JOB_VIEWED),
        ActivityType.JOB_VIEWED,
        ActivityActorType.SEEKER,
        s.value(),
        TargetType.JOB_POSTING,
        j.value().toString(),
        null);
    assertThat(h.signals()).hasSize(1);
    assertThat(h.signals().get(0).signalType()).isEqualTo("VIEWED");
    assertThat(h.signals().get(0).jobPostingId()).isEqualTo(j);
    assertThat(h.signals().get(0).weight()).isEqualTo(1.0);
  }

  @Test
  @DisplayName(
      "T-BC10-U02 AC-BC10-15 #30 JobViewed with a guestSessionId only, and with nothing at all: actor GUEST (with / without session), target JOB_POSTING J, no #37 (Q-BC10-P06)")
  void guestAndAnonymousView() {
    UUID session = h.newId();
    JobPostingId j = h.newJob();

    assertSuccess(h.deliver(new JobViewed(null, session, j)));
    assertSuccess(h.deliver(new JobViewed(null, null, j)));

    List<ActivityRecord> rows = h.records.ofType(ActivityType.JOB_VIEWED);
    assertThat(rows).hasSize(2);
    for (ActivityRecord r : rows) {
      assertRecord(
          r,
          ActivityType.JOB_VIEWED,
          ActivityActorType.GUEST,
          null,
          TargetType.JOB_POSTING,
          j.value().toString(),
          null);
    }
    assertThat(rows.stream().map(ActivityRecord::guestSessionId))
        .containsExactlyInAnyOrder(session.toString(), null);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC10-01 #32 SearchSaved(S, X): SEARCH_SAVED, actor SEEKER S, target SAVED_SEARCH X; no #37 even with consent")
  void searchSaved() {
    JobSeekerId s = h.newSeeker();
    UUID saved = h.newId();
    h.consent(s, true);

    assertSuccess(h.deliver(new SearchSaved(s, saved)));

    assertRecord(
        h.only(ActivityType.SEARCH_SAVED),
        ActivityType.SEARCH_SAVED,
        ActivityActorType.SEEKER,
        s.value(),
        TargetType.SAVED_SEARCH,
        saved.toString(),
        null);
    assertThat(h.signals()).isEmpty();
  }

  @Test
  @DisplayName(
      "NFR-39 Q-BC10-P01 logs carry ids, event type and codes only: delivering searches with a recognisable keyword writes no log line containing it, at any level")
  void keywordsAreNeverLogged() {
    JobSeekerId s = h.newSeeker();
    try (LogCapture logs = new LogCapture()) {
      assertSuccess(h.deliver(new JobSearched(s, null, keywords("Zyxwvu Secretkeyword"), 1)));
      assertSuccess(
          h.deliver(new JobSearched(null, h.newId(), keywords("Zyxwvu Secretkeyword"), 1)));
      assertThat(logs.texts()).noneMatch(t -> t.toLowerCase(Locale.ROOT).contains("secretkeyword"));
    }
    assertThat(h.records.ofType(ActivityType.JOB_SEARCHED)).hasSize(2);
  }
}
