package org.jobsite.jobposting.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-07")
class JobPostingStatusTransitionsTest {

  @Test
  void ownerMayPublishPauseResumeAndArchive() {
    assertThat(allowed(JobPostingStatus.DRAFT, JobPostingStatus.ACTIVE, StatusActorType.EMPLOYER))
        .isTrue();
    assertThat(allowed(JobPostingStatus.ACTIVE, JobPostingStatus.PAUSED, StatusActorType.EMPLOYER))
        .isTrue();
    assertThat(allowed(JobPostingStatus.PAUSED, JobPostingStatus.ACTIVE, StatusActorType.EMPLOYER))
        .isTrue();
    assertThat(
            allowed(JobPostingStatus.EXPIRED, JobPostingStatus.ARCHIVED, StatusActorType.EMPLOYER))
        .isTrue();
  }

  @Test
  void onlySystemExpiresAndOnlyAdminSuspends() {
    assertThat(allowed(JobPostingStatus.ACTIVE, JobPostingStatus.EXPIRED, StatusActorType.SYSTEM))
        .isTrue();
    assertThat(allowed(JobPostingStatus.ACTIVE, JobPostingStatus.EXPIRED, StatusActorType.EMPLOYER))
        .isFalse();
    assertThat(allowed(JobPostingStatus.ACTIVE, JobPostingStatus.SUSPENDED, StatusActorType.ADMIN))
        .isTrue();
    assertThat(
            allowed(JobPostingStatus.ACTIVE, JobPostingStatus.SUSPENDED, StatusActorType.EMPLOYER))
        .isFalse();
  }

  @Test
  void suspendedPostingIsLockedForTheOwner() {
    for (JobPostingStatus to : JobPostingStatus.values()) {
      assertThat(allowed(JobPostingStatus.SUSPENDED, to, StatusActorType.EMPLOYER)).isFalse();
    }
    assertThat(allowed(JobPostingStatus.SUSPENDED, JobPostingStatus.ACTIVE, StatusActorType.ADMIN))
        .isTrue();
  }

  @Test
  void archivedIsTerminal() {
    for (JobPostingStatus to : JobPostingStatus.values()) {
      for (StatusActorType actor : StatusActorType.values()) {
        assertThat(allowed(JobPostingStatus.ARCHIVED, to, actor)).isFalse();
      }
    }
  }

  @Test
  void reimportDecisionFollowsTheStatus() {
    LocalDate today = LocalDate.of(2026, 5, 1);
    assertThat(PartnerReimportPolicy.decide(JobPostingStatus.ACTIVE, today, today))
        .isEqualTo(ReimportDecision.UPDATE_WITH_EVENT);
    assertThat(PartnerReimportPolicy.decide(JobPostingStatus.EXPIRED, today.plusDays(1), today))
        .isEqualTo(ReimportDecision.RENEW);
    assertThat(PartnerReimportPolicy.decide(JobPostingStatus.EXPIRED, today, today))
        .isEqualTo(ReimportDecision.UPDATE_SILENT);
    assertThat(PartnerReimportPolicy.decide(JobPostingStatus.PAUSED, today, today))
        .isEqualTo(ReimportDecision.UPDATE_SILENT);
    assertThat(PartnerReimportPolicy.decide(JobPostingStatus.ARCHIVED, today, today))
        .isEqualTo(ReimportDecision.REJECT);
  }

  private static boolean allowed(JobPostingStatus from, JobPostingStatus to, StatusActorType who) {
    return JobPostingStatusTransitions.isAllowed(from, to, who);
  }
}
