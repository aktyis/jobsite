package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.groups.Tuple;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness.Emp;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.query.JobPostingSummaryView;
import org.jobsite.jobposting.application.query.ListJobPostingsQuery;
import org.jobsite.jobposting.contracts.api.GroupCountView;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S7 — admin reads for BC-14: list, status history, published counts (XR-17, G-XQ-10). */
@Tag("BC-07")
class AdminReadsAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  @Test
  @DisplayName(
      "T-BC07-A23 JobPostingAdminReader.list({SUSPENDED}, 0, 20) with 3 SUSPENDED of 10 postings -> Page(items 3, page 0, size 20, totalItems 3), employer and partner postings included with their source fields")
  void listSuspended() {
    Emp e = h.givenEmployer();
    for (int i = 0; i < 7; i++) {
      h.givenActive(e);
    }
    JobPostingId s1 = h.givenActive(e);
    JobPostingId s2 = h.givenActive(e);
    JobPostingId partner = h.givenPartnerPosting("R-3");
    h.givenSuspended(s1);
    h.givenSuspended(s2);
    h.givenSuspended(partner);

    Page<JobPostingAdminSummary> page = h.adminReader.list(Set.of("SUSPENDED"), 0, 20);

    assertThat(page.page()).isZero();
    assertThat(page.size()).isEqualTo(20);
    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.items())
        .extracting(JobPostingAdminSummary::jobPostingId)
        .containsExactlyInAnyOrder(s1, s2, partner);
    JobPostingAdminSummary p =
        page.items().stream()
            .filter(i -> i.jobPostingId().equals(partner))
            .findFirst()
            .orElseThrow();
    assertThat(p.sourceType()).isEqualTo("PARTNER");
    assertThat(p.partnerId()).isEqualTo(JobPostingHarness.PARTNER);
    assertThat(p.employerId()).isNull();
    assertThat(p.sourceName()).isEqualTo(JobPostingHarness.SOURCE_NAME);
    assertThat(p.status()).isEqualTo("SUSPENDED");
    JobPostingAdminSummary emp =
        page.items().stream().filter(i -> i.jobPostingId().equals(s1)).findFirst().orElseThrow();
    assertThat(emp.sourceType()).isEqualTo("EMPLOYER");
    assertThat(emp.employerId()).isEqualTo(e.employerId());
    assertThat(emp.partnerId()).isNull();
    assertThat(emp.title()).isEqualTo(h.view(s1).title());
    assertThat(emp.deadline()).isEqualTo(h.view(s1).deadline());
    assertThat(emp.publishedAt()).isEqualTo(h.view(s1).publishedAt());
    assertThat(emp.hasFlaggedCodes()).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC07-22 an ADMIN lists postings of any status and any owner: ListJobPostings as ADMIN and JobPostingAdminReader.list(empty = all) include DRAFT, ACTIVE, PAUSED of two employers and the partner posting")
  void adminSeesEverything() {
    Emp a = h.givenEmployer();
    Emp b = h.givenEmployer();
    JobPostingId draft = h.givenDraft(a);
    JobPostingId active = h.givenActive(b);
    JobPostingId paused = h.givenPaused(a);
    JobPostingId partner = h.givenPartnerPosting("R-4");

    Page<JobPostingSummaryView> viaQuery =
        assertSuccess(
            h.bus.ask(new ListJobPostingsQuery(JobPostingHarness.admin(), Set.of(), null, 0, 50)));
    assertThat(viaQuery.items())
        .extracting(JobPostingSummaryView::id, JobPostingSummaryView::status)
        .containsExactlyInAnyOrder(
            Tuple.tuple(draft.value(), "DRAFT"),
            Tuple.tuple(active.value(), "ACTIVE"),
            Tuple.tuple(paused.value(), "PAUSED"),
            Tuple.tuple(partner.value(), "ACTIVE"));
    assertThat(viaQuery.items())
        .filteredOn(s -> s.id().equals(partner.value()))
        .extracting(JobPostingSummaryView::sourceType)
        .containsExactly("PARTNER");

    Page<JobPostingAdminSummary> viaReader = h.adminReader.list(Set.of(), 0, 100);
    assertThat(viaReader.totalItems()).isEqualTo(4);
    assertThat(viaReader.items())
        .extracting(JobPostingAdminSummary::jobPostingId)
        .containsExactlyInAnyOrder(draft, active, paused, partner);
  }

  @Test
  @DisplayName(
      "T-BC07-A24 AC-BC07-22 JobPostingAdminReader.statusHistory(id) -> entries in sequence order; unknown id -> empty list")
  void statusHistory() {
    Emp e = h.givenEmployer();
    JobPostingId id = h.givenPaused(e);

    List<JobPostingStatusChangeView> history = h.adminReader.statusHistory(id);

    assertThat(history)
        .extracting(JobPostingStatusChangeView::toStatus)
        .containsExactly("DRAFT", "ACTIVE", "PAUSED");
    assertThat(history)
        .extracting(JobPostingStatusChangeView::sequence)
        .isSorted()
        .doesNotHaveDuplicates();
    assertThat(h.adminReader.statusHistory(new JobPostingId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A25 AC-BC07-31 Q-BC07-P18 countPublished over [from, to): 4 in range (2 Ramallah, 2 Gaza; one later paused, still counted) and 1 before -> GOVERNORATE [GAZA 2, RAMALLAH 2], REGION [GAZA 2, WEST_BANK 2], CONTRACT_TYPE, OCCUPATION, POSTING_SOURCE; SECTOR -> JOB_POSTING_UNSUPPORTED_GROUPING; from >= to -> JOB_POSTING_VALIDATION_FAILED")
  void countPublished() {
    Emp e = h.givenEmployer();
    h.givenActive(e);
    h.clock.advance(Duration.ofDays(1));
    Instant from = h.clock.instant();
    JobPostingId r1 = h.givenActive(e);
    h.givenActive(e);
    h.givenActive(
        e,
        h.details()
            .work(
                WorkArrangement.PHYSICAL,
                FakeTaxonomyCodeChecker.GAZA,
                FakeTaxonomyCodeChecker.RIMAL));
    h.givenActive(
        e, h.details().work(WorkArrangement.PHYSICAL, FakeTaxonomyCodeChecker.GAZA, null));
    assertSuccess(h.bus.send(new PauseJobPostingCommand(e.actor(), r1)));
    h.clock.advance(Duration.ofHours(1));
    Instant to = h.clock.instant();

    assertThat(assertSuccess(h.adminReader.countPublished("GOVERNORATE", from, to)))
        .containsExactly(new GroupCountView("GAZA", 2), new GroupCountView("RAMALLAH", 2));
    assertThat(assertSuccess(h.adminReader.countPublished("REGION", from, to)))
        .containsExactly(new GroupCountView("GAZA", 2), new GroupCountView("WEST_BANK", 2));
    assertThat(assertSuccess(h.adminReader.countPublished("CONTRACT_TYPE", from, to)))
        .containsExactly(new GroupCountView("FULL_TIME", 4));
    assertThat(assertSuccess(h.adminReader.countPublished("OCCUPATION", from, to)))
        .containsExactly(new GroupCountView(FakeTaxonomyCodeChecker.DEVELOPER, 4));
    assertThat(assertSuccess(h.adminReader.countPublished("POSTING_SOURCE", from, to)))
        .containsExactly(new GroupCountView("EMPLOYER", 4));
    assertFailure(
        h.adminReader.countPublished("SECTOR", from, to),
        Codes.UNSUPPORTED_GROUPING,
        ErrorKind.VALIDATION);
    assertFailure(
        h.adminReader.countPublished("GOVERNORATE", to, from),
        Codes.VALIDATION_FAILED,
        ErrorKind.VALIDATION);
    assertFailure(h.adminReader.countPublished("GOVERNORATE", from, from), Codes.VALIDATION_FAILED);
  }

  @Test
  @DisplayName(
      "AC-BC07-31 Q-BC07-P18 groups without a value count as UNSPECIFIED (ONLINE posting: no governorate; partner posting: no occupation); POSTING_SOURCE separates EMPLOYER and PARTNER")
  void unspecifiedGroups() {
    Emp e = h.givenEmployer();
    h.clock.advance(Duration.ofDays(3));
    Instant from = h.clock.instant();
    h.givenActive(e, h.details().work(WorkArrangement.ONLINE, null, null));
    h.givenPartnerPosting("R-8");
    h.clock.advance(Duration.ofMinutes(5));
    Instant to = h.clock.instant();

    assertThat(assertSuccess(h.adminReader.countPublished("GOVERNORATE", from, to)))
        .containsExactly(
            new GroupCountView(FakeTaxonomyCodeChecker.HEBRON, 1),
            new GroupCountView("UNSPECIFIED", 1));
    assertThat(assertSuccess(h.adminReader.countPublished("OCCUPATION", from, to)))
        .containsExactly(
            new GroupCountView(FakeTaxonomyCodeChecker.DEVELOPER, 1),
            new GroupCountView("UNSPECIFIED", 1));
    assertThat(assertSuccess(h.adminReader.countPublished("POSTING_SOURCE", from, to)))
        .containsExactly(new GroupCountView("EMPLOYER", 1), new GroupCountView("PARTNER", 1));
  }

  @Test
  @DisplayName(
      "T-BC07-A30 CX-05 Q-BC07-P02 JobPostingAdminReader.list(Set.of(), -1, 20), (…, 0, 0), (…, 0, 101) and an unknown status name -> IllegalArgumentException")
  void listPreconditions() {
    assertThatThrownBy(() -> h.adminReader.list(Set.of(), -1, 20))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.adminReader.list(Set.of(), 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.adminReader.list(Set.of(), 0, 101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.adminReader.list(Set.of("BOGUS"), 0, 20))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(h.adminReader.list(Set.of(), 0, 100).items()).isEmpty();
  }
}
