package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.RenewJobPostingCommand;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S5 — expiry scheduler and renewal (US-40). */
@Tag("BC-07")
class ExpiryAndRenewalAcceptanceTest {

  @Test
  @DisplayName(
      "T-BC07-A08 AC-BC07-11 AC-BC07-12 Q-BC07-P14 3 due ACTIVE autoClose postings, 1 without autoClose, 1 PAUSED past its deadline; JobExpiryRunner.runOnce() with batch 2 -> exactly 3 JobExpired(expiredAt = now), history actor SYSTEM; the others untouched; a second run adds nothing")
  void expiryRunner() {
    JobPostingSettings defaults = JobPostingSettings.defaults();
    JobPostingHarness h =
        new JobPostingHarness(
            new JobPostingSettings(
                defaults.zone(), 2, defaults.pauseBatch(), defaults.retiredCodeFlagBatch()));
    Emp e = h.givenEmployer();
    LocalDate tomorrow = h.today().plusDays(1);
    JobPostingId a1 = h.givenActive(e, h.details().deadline(tomorrow, true));
    JobPostingId a2 = h.givenActive(e, h.details().deadline(tomorrow, true));
    JobPostingId a3 = h.givenActive(e, h.details().deadline(tomorrow, true));
    JobPostingId manual = h.givenActive(e, h.details().deadline(tomorrow, false));
    JobPostingId paused = h.givenActive(e, h.details().deadline(tomorrow, true));
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), paused)));
    h.clock.advance(Duration.ofDays(2));
    Instant now = h.clock.instant();
    h.events.clear();

    h.expiryRunner.runOnce();

    assertThat(h.events.eventsOfType(JobExpired.class))
        .containsExactlyInAnyOrder(
            new JobExpired(a1, now), new JobExpired(a2, now), new JobExpired(a3, now));
    assertThat(h.events.events()).hasSize(3);
    for (JobPostingId id : List.of(a1, a2, a3)) {
      assertThat(h.view(id).status()).isEqualTo("EXPIRED");
      assertThat(h.view(id).searchable()).isFalse();
      List<JobPostingStatusChangeView> history = h.history(id);
      JobPostingStatusChangeView last = history.get(history.size() - 1);
      assertThat(last.fromStatus()).isEqualTo("ACTIVE");
      assertThat(last.toStatus()).isEqualTo("EXPIRED");
      assertThat(last.actorType()).isEqualTo("SYSTEM");
      assertThat(last.actorId()).isNull();
    }
    assertThat(h.view(manual).status()).isEqualTo("ACTIVE");
    assertThat(h.view(paused).status()).isEqualTo("PAUSED");

    h.expiryRunner.runOnce();
    assertThat(h.events.events()).hasSize(3);
  }

  @Test
  @DisplayName(
      "BC07-Q08 the deadline passes by the Asia/Hebron date, not the UTC date: deadline D, 21:30Z on D (23:30 local) -> not expired; 22:30Z on D (00:30 local on D+1) -> EXPIRED")
  void hebronDate() {
    JobPostingHarness h = new JobPostingHarness();
    Emp e = h.givenEmployer();
    LocalDate d = h.today().plusDays(1);
    JobPostingId id = h.givenActive(e, h.details().deadline(d, true));
    assertThat(
            ZoneId.of("Asia/Hebron")
                .getRules()
                .getOffset(d.atStartOfDay().toInstant(java.time.ZoneOffset.UTC))
                .getTotalSeconds())
        .as("winter offset of Asia/Hebron")
        .isEqualTo(7200);

    h.clock.set(d.atTime(21, 30).toInstant(java.time.ZoneOffset.UTC));
    h.expiryRunner.runOnce();
    assertThat(h.view(id).status()).isEqualTo("ACTIVE");

    h.clock.set(d.atTime(22, 30).toInstant(java.time.ZoneOffset.UTC));
    h.expiryRunner.runOnce();
    assertThat(h.view(id).status()).isEqualTo("EXPIRED");
  }

  @Test
  @DisplayName(
      "AC-BC07-13 INV-BC07-04 renew an EXPIRED posting with a future deadline -> ACTIVE, deadline and autoClose replaced, JobPublished(publishedAt of the first publication, new deadline), history EXPIRED->ACTIVE (EMPLOYER); today or a past date -> JOB_POSTING_DEADLINE_NOT_IN_FUTURE; another employer -> JOB_POSTING_NOT_OWNER")
  void renew() {
    JobPostingHarness h = new JobPostingHarness();
    Emp e = h.givenEmployer();
    Emp other = h.givenEmployer();
    JobPostingId id = h.givenExpired(e);
    Instant firstPublished = h.view(id).publishedAt();
    h.events.clear();

    assertFailure(
        h.bus.send(new RenewJobPostingCommand(e.actor(), id, h.today(), true)),
        Codes.DEADLINE_NOT_IN_FUTURE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.send(new RenewJobPostingCommand(e.actor(), id, h.today().minusDays(1), true)),
        Codes.DEADLINE_NOT_IN_FUTURE);
    assertFailure(
        h.bus.send(new RenewJobPostingCommand(other.actor(), id, h.today().plusDays(30), true)),
        Codes.NOT_OWNER,
        ErrorKind.FORBIDDEN);
    assertThat(h.view(id).status()).isEqualTo("EXPIRED");
    assertThat(h.events.events()).isEmpty();

    LocalDate newDeadline = h.today().plusDays(30);
    assertSuccess(h.bus.send(new RenewJobPostingCommand(e.actor(), id, newDeadline, false)));

    assertThat(h.view(id).status()).isEqualTo("ACTIVE");
    assertThat(h.view(id).deadline()).isEqualTo(newDeadline);
    assertThat(h.view(id).autoClose()).isFalse();
    assertThat(h.view(id).publishedAt()).isEqualTo(firstPublished);
    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobPublished(
                id, e.employerId(), PostingSourceType.EMPLOYER, firstPublished, newDeadline));
    List<JobPostingStatusChangeView> history = h.history(id);
    JobPostingStatusChangeView last = history.get(history.size() - 1);
    assertThat(last.fromStatus()).isEqualTo("EXPIRED");
    assertThat(last.toStatus()).isEqualTo("ACTIVE");
    assertThat(last.actorType()).isEqualTo("EMPLOYER");
    assertThat(last.actorId()).isEqualTo(e.owner().value());
  }

  @Test
  @DisplayName(
      "INV-BC07-08 renew re-checks taxonomy: a required skill retired while the posting was EXPIRED -> JOB_POSTING_INACTIVE_TAXONOMY_CODE; stays EXPIRED, no event")
  void renewChecksTaxonomy() {
    JobPostingHarness h = new JobPostingHarness();
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenExpired(e);
    h.taxonomy.retireSkill(FakeTaxonomyCodeChecker.JAVA);
    h.events.clear();

    assertFailure(
        h.bus.send(new RenewJobPostingCommand(e.actor(), id, h.today().plusDays(30), true)),
        Codes.INACTIVE_TAXONOMY_CODE);

    assertThat(h.view(id).status()).isEqualTo("EXPIRED");
    assertThat(h.events.events()).isEmpty();
  }
}
