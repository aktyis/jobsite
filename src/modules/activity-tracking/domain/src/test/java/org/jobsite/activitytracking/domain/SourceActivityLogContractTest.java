package org.jobsite.activitytracking.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.AccountKind;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.model.PurgeRunStatus;
import org.jobsite.activitytracking.domain.model.SearchFilter;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SourceActivityLogContractTest {

  private record Case(SourceActivity source, String eventType, UUID principal) {}

  private static final UUID APPLICATION = UUID.fromString("00000000-0000-4000-8000-0000000000a1");
  private static final UUID ACCOUNT = UUID.fromString("00000000-0000-4000-8000-0000000000a2");
  private static final PartnerId PARTNER =
      new PartnerId(UUID.fromString("00000000-0000-4000-8000-0000000000a3"));
  private static final SearchFilter FILTER =
      new SearchFilter("k", null, null, null, null, null, null, null);

  private static List<Case> cases() {
    UUID s = Fixtures.SEEKER.value();
    UUID e = Fixtures.EMPLOYER.value();
    UUID j = Fixtures.JOB.value();
    return List.of(
        new Case(new SourceActivity.SeekerRegistered(Fixtures.SEEKER), "JobSeekerRegistered", s),
        new Case(
            new SourceActivity.OnboardingLevelCompleted(Fixtures.SEEKER, 2),
            "OnboardingLevelCompleted",
            s),
        new Case(
            new SourceActivity.SeekerReactivated(Fixtures.SEEKER, false),
            "JobSeekerReactivated",
            s),
        new Case(new SourceActivity.EmployerRegistered(Fixtures.EMPLOYER), "EmployerRegistered", e),
        new Case(
            new SourceActivity.JobPublished(Fixtures.JOB, Fixtures.EMPLOYER, false),
            "JobPublished",
            j),
        new Case(
            new SourceActivity.JobSearched(Fixtures.SEEKER, null, FILTER, 3), "JobSearched", s),
        new Case(new SourceActivity.JobSearched(null, "guest", FILTER, 3), "JobSearched", null),
        new Case(new SourceActivity.JobViewed(Fixtures.SEEKER, null, Fixtures.JOB), "JobViewed", s),
        new Case(new SourceActivity.JobViewed(null, "guest", Fixtures.JOB), "JobViewed", null),
        new Case(new SourceActivity.JobSaved(Fixtures.SEEKER, Fixtures.JOB), "JobSaved", s),
        new Case(new SourceActivity.SearchSaved(Fixtures.SEEKER, APPLICATION), "SearchSaved", s),
        new Case(
            new SourceActivity.MatchGenerated(Fixtures.SEEKER, Fixtures.JOB), "MatchGenerated", s),
        new Case(
            new SourceActivity.ShortlistGenerated(Fixtures.EMPLOYER, Fixtures.JOB),
            "ShortlistGenerated",
            e),
        new Case(
            new SourceActivity.CandidateAddedToTalentPool(Fixtures.EMPLOYER, Fixtures.SEEKER),
            "CandidateAddedToTalentPool",
            e),
        new Case(
            new SourceActivity.CandidateSearchPerformed(Fixtures.EMPLOYER, null, null, 1),
            "CandidateSearchPerformed",
            e),
        new Case(new SourceActivity.PartnerOnboarded(PARTNER), "PartnerOnboarded", PARTNER.value()),
        new Case(new SourceActivity.JobApplied(Fixtures.SEEKER, Fixtures.JOB), "JobApplied", s),
        new Case(
            new SourceActivity.ApplicationStatusChanged(
                APPLICATION, "SHORTLISTED", Fixtures.SEEKER, Fixtures.JOB, Fixtures.EMPLOYER),
            "ApplicationStatusChanged",
            APPLICATION),
        new Case(
            new SourceActivity.CandidateHired(Fixtures.SEEKER, Fixtures.JOB), "CandidateHired", s),
        new Case(new SourceActivity.AccountLocked(ACCOUNT, null), "AccountLocked", ACCOUNT),
        new Case(
            new SourceActivity.UserAccountActivated(ACCOUNT, AccountKind.SEEKER),
            "UserAccountActivated",
            ACCOUNT));
  }

  @Test
  @DisplayName("every source variant names its event type and its principal id for the logs")
  void logContract() {
    for (Case c : cases()) {
      assertThat(c.source().eventType()).as("%s", c.source()).isEqualTo(c.eventType());
      assertThat(c.source().principalId()).as("%s", c.source()).isEqualTo(c.principal());
    }
    assertThat(cases().stream().map(c -> c.source().getClass()).distinct().count())
        .isEqualTo(SourceActivity.class.getPermittedSubclasses().length);
  }

  @Test
  @DisplayName("PurgeRun.fail keeps an error of exactly 1000 chars, cuts longer, defaults blank")
  void failTextBound() {
    PurgeRun run = PurgeRun.start(UUID.randomUUID(), Instant.EPOCH);
    Instant at = Instant.EPOCH.plusSeconds(1);
    String exact = "x".repeat(PurgeRun.MAX_ERROR_LENGTH);
    assertThat(run.fail(at, Map.of(), exact).error()).isEqualTo(exact);
    assertThat(run.fail(at, Map.of(), exact + "y").error()).isEqualTo(exact);
    assertThat(run.fail(at, Map.of(), null).error()).isEqualTo(ActivityTrackingErrors.PURGE_FAILED);
    assertThat(run.fail(at, Map.of(), "  ").error()).isEqualTo(ActivityTrackingErrors.PURGE_FAILED);
    PurgeRun failed = run.fail(at, Map.of(ActivityType.JOB_VIEWED, 2L), "boom");
    assertThat(failed.status()).isEqualTo(PurgeRunStatus.FAILED);
    assertThat(failed.totalDeleted()).isEqualTo(2L);
  }
}
