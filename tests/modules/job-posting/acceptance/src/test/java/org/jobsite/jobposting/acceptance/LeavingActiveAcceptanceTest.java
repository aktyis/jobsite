package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** AC-BC07-16 (closes in S7): leaving ACTIVE is always announced and hides the posting. */
@Tag("BC-07")
class LeavingActiveAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  @Test
  @DisplayName(
      "AC-BC07-16 ACTIVE -> PAUSED / EXPIRED / ARCHIVED / SUSPENDED emits exactly #25 JobPaused / #26 JobExpired / #27 JobArchived / #28 JobSuspended, and JobPostingView.searchable is false in each status")
  void everyExitIsAnnounced() {
    Emp e = h.givenEmployer();
    JobPostingId paused = h.givenActive(e);
    JobPostingId archived = h.givenActive(e);
    JobPostingId suspended = h.givenActive(e);
    JobPostingId expired = h.givenActive(e, h.details().deadline(h.today().plusDays(1), true));
    h.events.clear();

    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), paused)));
    assertSuccess(h.bus.send(new ArchiveJobPostingCommand(e.actor(), archived)));
    assertSuccess(
        h.moderation.suspend(
            suspended, JobPostingHarness.ADMIN, JobSuspensionReason.INAPPROPRIATE_CONTENT, null));
    h.clock.advance(Duration.ofDays(2));
    h.expiryRunner.runOnce();

    assertThat(h.eventsFor(paused)).containsExactly(new JobPaused(paused));
    assertThat(h.eventsFor(archived)).containsExactly(new JobArchived(archived));
    assertThat(h.eventsFor(suspended))
        .containsExactly(
            new JobSuspended(
                suspended, JobSuspensionReason.INAPPROPRIATE_CONTENT, JobPostingHarness.ADMIN));
    assertThat(h.eventsFor(expired)).containsExactly(new JobExpired(expired, h.clock.instant()));
    for (JobPostingId id : new JobPostingId[] {paused, archived, suspended, expired}) {
      assertThat(h.view(id).searchable()).as(h.view(id).status()).isFalse();
    }
    assertThat(h.view(expired).status()).isEqualTo("EXPIRED");
  }
}
