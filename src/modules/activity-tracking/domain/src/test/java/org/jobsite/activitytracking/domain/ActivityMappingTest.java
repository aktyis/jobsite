package org.jobsite.activitytracking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.activitytracking.domain.Fixtures.EMPLOYER;
import static org.jobsite.activitytracking.domain.Fixtures.JOB;
import static org.jobsite.activitytracking.domain.Fixtures.SEEKER;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.AccountKind;
import org.jobsite.activitytracking.domain.model.ActivityActorType;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.MappedActivity;
import org.jobsite.activitytracking.domain.model.SearchFilter;
import org.jobsite.activitytracking.domain.model.SignalCandidate;
import org.jobsite.activitytracking.domain.model.SignalType;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.activitytracking.domain.model.TargetRef;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.activitytracking.domain.policy.ActivityMapping;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ActivityMappingTest {

  private static MappedActivity map(SourceActivity source) {
    return ActivityMapping.map(source).orElseThrow();
  }

  private static SearchFilter keywords(String keywords) {
    return new SearchFilter(keywords, null, null, null, null, null, null, null);
  }

  @Test
  @DisplayName(
      "T-BC10-U01 JobViewed by a seeker: JOB_VIEWED, actor SEEKER, target JOB_POSTING, VIEWED candidate")
  void viewedBySeeker() {
    MappedActivity m = map(new SourceActivity.JobViewed(SEEKER, null, JOB));
    assertThat(m.activityType()).isEqualTo(ActivityType.JOB_VIEWED);
    assertThat(m.actorType()).isEqualTo(ActivityActorType.SEEKER);
    assertThat(m.actorId()).isEqualTo(SEEKER.value());
    assertThat(m.target()).isEqualTo(new TargetRef(TargetType.JOB_POSTING, JOB.value().toString()));
    assertThat(m.candidate()).contains(new SignalCandidate(SEEKER, SignalType.VIEWED, JOB));
  }

  @Test
  @DisplayName(
      "T-BC10-U02 JobViewed with a guest session only: actor GUEST with the session, no candidate; no session at all is a GUEST with a null session")
  void viewedByGuest() {
    MappedActivity guest = map(new SourceActivity.JobViewed(null, "session-1", JOB));
    assertThat(guest.actorType()).isEqualTo(ActivityActorType.GUEST);
    assertThat(guest.guestSessionId()).isEqualTo("session-1");
    assertThat(guest.actorId()).isNull();
    assertThat(guest.candidate()).isEmpty();
    MappedActivity anonymous = map(new SourceActivity.JobViewed(null, null, JOB));
    assertThat(anonymous.actorType()).isEqualTo(ActivityActorType.GUEST);
    assertThat(anonymous.guestSessionId()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC10-U03 JobSearched with a long untidy keyword: lower-cased, whitespace collapsed, cut at 100; resultCount kept; SEARCHED candidate without a job")
  void searchedKeywordsNormalised() {
    String raw = "  Senior   NURSE  " + "Intensive".repeat(20) + " tail";
    MappedActivity m = map(new SourceActivity.JobSearched(SEEKER, null, keywords(raw), 12));
    assertThat(m.activityType()).isEqualTo(ActivityType.JOB_SEARCHED);
    assertThat(m.details()).containsEntry("resultCount", "12");
    assertThat(m.details().get("keywords")).hasSize(100).startsWith("senior nurse intensive");
    assertThat(m.target()).isNull();
    assertThat(m.candidate()).contains(new SignalCandidate(SEEKER, SignalType.SEARCHED, null));
  }

  @Test
  @DisplayName(
      "Q-BC10-P11 JobSearched filters: codes sorted and joined by ','; a blank keyword and empty filters leave no entry")
  void searchedFilters() {
    SearchFilter filter =
        new SearchFilter(
            "   ",
            Set.of("PART_TIME", "FULL_TIME"),
            Set.of("B", "A"),
            Set.of(),
            "BACHELOR",
            "",
            Set.of("G2", "G1"),
            Set.of("L1"));
    MappedActivity m = map(new SourceActivity.JobSearched(null, "s", filter, 0));
    assertThat(m.details())
        .containsOnly(
            org.assertj.core.api.Assertions.entry("resultCount", "0"),
            org.assertj.core.api.Assertions.entry("contractTypes", "FULL_TIME,PART_TIME"),
            org.assertj.core.api.Assertions.entry("skills", "A,B"),
            org.assertj.core.api.Assertions.entry("educationLevel", "BACHELOR"),
            org.assertj.core.api.Assertions.entry("governorates", "G1,G2"),
            org.assertj.core.api.Assertions.entry("localities", "L1"));
    assertThat(m.candidate()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U04 CandidateAddedToTalentPool: actor EMPLOYER, target JOB_SEEKER, subject = seeker, ADDED_TO_POOL candidate")
  void addedToPool() {
    MappedActivity m = map(new SourceActivity.CandidateAddedToTalentPool(EMPLOYER, SEEKER));
    assertThat(m.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(m.actorId()).isEqualTo(EMPLOYER.value());
    assertThat(m.target())
        .isEqualTo(new TargetRef(TargetType.JOB_SEEKER, SEEKER.value().toString()));
    assertThat(m.subjectSeekerId()).isEqualTo(SEEKER.value());
    assertThat(m.candidate()).contains(new SignalCandidate(SEEKER, SignalType.ADDED_TO_POOL, null));
  }

  @Test
  @DisplayName(
      "T-BC10-U05 ApplicationStatusChanged to SHORTLISTED: employer actor, application target, subject, SHORTLISTED candidate; REJECTED or no seeker: no candidate")
  void statusChanged() {
    UUID application = UUID.randomUUID();
    MappedActivity shortlisted =
        map(
            new SourceActivity.ApplicationStatusChanged(
                application, "SHORTLISTED", SEEKER, JOB, EMPLOYER));
    assertThat(shortlisted.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(shortlisted.actorId()).isEqualTo(EMPLOYER.value());
    assertThat(shortlisted.target())
        .isEqualTo(new TargetRef(TargetType.APPLICATION, application.toString()));
    assertThat(shortlisted.subjectSeekerId()).isEqualTo(SEEKER.value());
    assertThat(shortlisted.details())
        .containsOnlyKeys("newStatus")
        .containsEntry("newStatus", "SHORTLISTED");
    assertThat(shortlisted.candidate())
        .contains(new SignalCandidate(SEEKER, SignalType.SHORTLISTED, JOB));
    assertThat(
            map(new SourceActivity.ApplicationStatusChanged(
                    application, "REJECTED", SEEKER, JOB, EMPLOYER))
                .candidate())
        .isEmpty();
    MappedActivity purged =
        map(
            new SourceActivity.ApplicationStatusChanged(
                application, "SHORTLISTED", null, JOB, EMPLOYER));
    assertThat(purged.subjectSeekerId()).isNull();
    assertThat(purged.candidate()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U06 CandidateHired: business CANDIDATE_HIRED, employer actor without an id, subject = seeker, HIRED candidate")
  void hired() {
    MappedActivity m = map(new SourceActivity.CandidateHired(SEEKER, JOB));
    assertThat(m.activityType()).isEqualTo(ActivityType.CANDIDATE_HIRED);
    assertThat(m.activityType().business()).isTrue();
    assertThat(m.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(m.actorId()).isNull();
    assertThat(m.subjectSeekerId()).isEqualTo(SEEKER.value());
    assertThat(m.candidate()).contains(new SignalCandidate(SEEKER, SignalType.HIRED, JOB));
  }

  @Test
  @DisplayName(
      "T-BC10-U07 MatchGenerated: business MATCH_GENERATED, actor SYSTEM without an id, job target, subject = seeker, no candidate")
  void matchGenerated() {
    MappedActivity m = map(new SourceActivity.MatchGenerated(SEEKER, JOB));
    assertThat(m.activityType()).isEqualTo(ActivityType.MATCH_GENERATED);
    assertThat(m.actorType()).isEqualTo(ActivityActorType.SYSTEM);
    assertThat(m.actorId()).isNull();
    assertThat(m.target()).isEqualTo(new TargetRef(TargetType.JOB_POSTING, JOB.value().toString()));
    assertThat(m.subjectSeekerId()).isEqualTo(SEEKER.value());
    assertThat(m.candidate()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U16 an event that is not an activity (a STAFF account activation) maps to nothing")
  void unmapped() {
    assertThat(
            ActivityMapping.map(
                new SourceActivity.UserAccountActivated(UUID.randomUUID(), AccountKind.STAFF)))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U17 CandidateSearchPerformed: employer actor, job target if present, resultCount and sorted skillCodes, no subject, no candidate")
  void candidateSearched() {
    MappedActivity withJob =
        map(new SourceActivity.CandidateSearchPerformed(EMPLOYER, JOB, List.of("S2", "S1"), 12));
    assertThat(withJob.activityType()).isEqualTo(ActivityType.CANDIDATE_SEARCHED);
    assertThat(withJob.actorId()).isEqualTo(EMPLOYER.value());
    assertThat(withJob.target())
        .isEqualTo(new TargetRef(TargetType.JOB_POSTING, JOB.value().toString()));
    assertThat(withJob.details())
        .containsOnly(
            org.assertj.core.api.Assertions.entry("resultCount", "12"),
            org.assertj.core.api.Assertions.entry("skillCodes", "S1,S2"));
    assertThat(withJob.subjectSeekerId()).isNull();
    assertThat(withJob.candidate()).isEmpty();
    MappedActivity withoutJob =
        map(new SourceActivity.CandidateSearchPerformed(EMPLOYER, null, List.of(), 3));
    assertThat(withoutJob.target()).isNull();
    assertThat(withoutJob.details()).containsOnlyKeys("resultCount");
  }

  @Test
  @DisplayName(
      "T-BC10-U18 JobSeekerReactivated: self = actor SEEKER; byAdmin = actor SYSTEM with subject; byAdmin in details; no candidate")
  void reactivated() {
    MappedActivity self = map(new SourceActivity.SeekerReactivated(SEEKER, false));
    assertThat(self.actorType()).isEqualTo(ActivityActorType.SEEKER);
    assertThat(self.actorId()).isEqualTo(SEEKER.value());
    assertThat(self.subjectSeekerId()).isNull();
    assertThat(self.details()).containsEntry("byAdmin", "false");
    MappedActivity admin = map(new SourceActivity.SeekerReactivated(SEEKER, true));
    assertThat(admin.actorType()).isEqualTo(ActivityActorType.SYSTEM);
    assertThat(admin.actorId()).isNull();
    assertThat(admin.subjectSeekerId()).isEqualTo(SEEKER.value());
    assertThat(admin.details()).containsEntry("byAdmin", "true");
    assertThat(admin.candidate()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U19 PartnerOnboarded: actor SYSTEM, target PARTNER; the record holds nothing but ids")
  void partnerOnboarded() {
    PartnerId partner = new PartnerId(UUID.randomUUID());
    MappedActivity m = map(new SourceActivity.PartnerOnboarded(partner));
    assertThat(m.actorType()).isEqualTo(ActivityActorType.SYSTEM);
    assertThat(m.target()).isEqualTo(new TargetRef(TargetType.PARTNER, partner.value().toString()));
    assertThat(m.details()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC10-U20 JobPublished of a partner job or without an employer: actor SYSTEM; by an employer: actor EMPLOYER")
  void published() {
    MappedActivity partner = map(new SourceActivity.JobPublished(JOB, null, true));
    assertThat(partner.actorType()).isEqualTo(ActivityActorType.SYSTEM);
    assertThat(partner.actorId()).isNull();
    assertThat(partner.target())
        .isEqualTo(new TargetRef(TargetType.JOB_POSTING, JOB.value().toString()));
    assertThat(map(new SourceActivity.JobPublished(JOB, EMPLOYER, true)).actorType())
        .isEqualTo(ActivityActorType.SYSTEM);
    assertThat(map(new SourceActivity.JobPublished(JOB, null, false)).actorType())
        .isEqualTo(ActivityActorType.SYSTEM);
    MappedActivity employer = map(new SourceActivity.JobPublished(JOB, EMPLOYER, false));
    assertThat(employer.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(employer.actorId()).isEqualTo(EMPLOYER.value());
    assertThat(employer.activityType().business()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC10-01 the remaining mappings: onboarding level, registrations, saved job and search, application, account events, shortlist")
  void remaining() {
    UUID account = UUID.randomUUID();
    MappedActivity level = map(new SourceActivity.OnboardingLevelCompleted(SEEKER, 3));
    assertThat(level.target()).isEqualTo(new TargetRef(TargetType.ONBOARDING_LEVEL, "3"));
    assertThat(level.details()).containsEntry("level", "3");
    assertThat(map(new SourceActivity.SeekerRegistered(SEEKER)).activityType())
        .isEqualTo(ActivityType.SEEKER_REGISTERED);
    MappedActivity employer = map(new SourceActivity.EmployerRegistered(EMPLOYER));
    assertThat(employer.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(employer.activityType()).isEqualTo(ActivityType.EMPLOYER_REGISTERED);
    assertThat(map(new SourceActivity.JobSaved(SEEKER, JOB)).candidate())
        .contains(new SignalCandidate(SEEKER, SignalType.SAVED, JOB));
    UUID saved = UUID.randomUUID();
    assertThat(map(new SourceActivity.SearchSaved(SEEKER, saved)).target())
        .isEqualTo(new TargetRef(TargetType.SAVED_SEARCH, saved.toString()));
    assertThat(map(new SourceActivity.JobApplied(SEEKER, JOB)).candidate())
        .contains(new SignalCandidate(SEEKER, SignalType.APPLIED, JOB));
    MappedActivity shortlist = map(new SourceActivity.ShortlistGenerated(EMPLOYER, JOB));
    assertThat(shortlist.activityType()).isEqualTo(ActivityType.SHORTLIST_GENERATED);
    assertThat(shortlist.actorId()).isEqualTo(EMPLOYER.value());
    MappedActivity activated =
        map(new SourceActivity.UserAccountActivated(account, AccountKind.EMPLOYER));
    assertThat(activated.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(activated.actorId()).isEqualTo(account);
    assertThat(
            map(new SourceActivity.UserAccountActivated(account, AccountKind.SEEKER)).actorType())
        .isEqualTo(ActivityActorType.SEEKER);
    assertThat(map(new SourceActivity.AccountLocked(account, null)).actorType())
        .isEqualTo(ActivityActorType.SEEKER);
    MappedActivity locked =
        map(new SourceActivity.AccountLocked(account, ActivityActorType.EMPLOYER));
    assertThat(locked.actorType()).isEqualTo(ActivityActorType.EMPLOYER);
    assertThat(locked.target())
        .isEqualTo(new TargetRef(TargetType.USER_ACCOUNT, account.toString()));
  }
}
