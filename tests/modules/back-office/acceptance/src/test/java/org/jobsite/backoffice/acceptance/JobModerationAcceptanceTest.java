package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.query.GetPostingModerationHistory;
import org.jobsite.backoffice.application.query.ListPostingsForModeration;
import org.jobsite.backoffice.application.query.ModerationCaseView;
import org.jobsite.backoffice.application.query.PostingModerationView;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.ModerationCaseResult;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S6: job moderation (US-57): T-BC14-A14, A15, A16, A27, A33, A34, A35 and the planner-added
 * A45 (= T-SAGA-ModerationAction-03). T-SAGA-ModerationAction-02 = A33 (happy path) and A35.
 *
 * <p>Decisions of the plan (G1, Q-BC14-P02): {@code reason} is required (1..1000, trimmed) for all
 * three decisions; {@code reasonCode} is required for SUSPEND and REMOVE only. SUSPEND sends the
 * reason to BC-07 as the note; REMOVE is {@code suspend(code, note = reason)} then {@code
 * remove(reason)}; REINSTATE is {@code reinstate(id, admin)} (the reason stays in BC-14).
 */
class JobModerationAcceptanceTest {

  private static final ModerationReasonCode CODE = ModerationReasonCode.MISLEADING_OR_FRAUDULENT;

  private BackOfficeHarness h;
  private JobPostingId job;
  private AdminId admin;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    job = h.newJob();
    admin = BackOfficeHarness.adminOf(h.admin);
  }

  private Result<ModerationCaseResult> moderate(
      ModerationDecision decision, ModerationReasonCode code, String reason) {
    return h.bus.send(new ModerateJobPosting(job, decision, code, reason, h.admin));
  }

  // ------------------------------------------------------------------ A14, A16

  @Test
  @DisplayName(
      "T-BC14-A14 AC-BC14-18 AC-BC14-19 AC-BC14-20 SUSPEND of an ACTIVE posting: BC-07 suspend(J, admin, code, note = \"fraud\"); the case is ACCEPTED with decision, code, reason, moderator and time; audit SUSPEND_JOB_POSTING; one #38; the result names the case")
  void suspendCreatesACaseAndAnAuditEntry() {
    h.jobPostings.posting(job, "ACTIVE");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.SUSPEND, CODE, "fraud"));

    assertThat(h.calls.sequence()).containsExactly("jobPostings.suspend");
    assertThat(h.calls.of("jobPostings.suspend").get(0).args())
        .containsExactly(job, admin, CODE, "fraud");
    ModerationCase moderationCase = h.cases.only();
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.SUSPEND_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("fraud");
    assertThat(moderationCase.id()).isEqualTo(result.moderationCaseId());
    assertThat(moderationCase.jobPostingId()).isEqualTo(job);
    assertThat(moderationCase.decision()).isEqualTo(ModerationDecision.SUSPEND);
    assertThat(moderationCase.reasonCode()).isEqualTo(CODE);
    assertThat(moderationCase.reason()).isEqualTo("fraud");
    assertThat(moderationCase.moderatorId()).isEqualTo(admin);
    assertThat(moderationCase.decidedAt()).isEqualTo(h.clock.instant());
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(moderationCase.ownerErrorCode()).isNull();
    assertThat(moderationCase.auditEntryId()).isEqualTo(entry.id());
    assertThat(moderationCase.suspendAuditEntryId()).isNull();
    assertSteps(result.result(), entry);
    assertThat(h.recorded()).hasSize(1);
    assertThat(h.jobPostings.statusOf(job)).isEqualTo("SUSPENDED");
  }

  @Test
  @DisplayName(
      "T-BC14-A14 Q-BC14-P02 every one of the six reason codes is passed to BC-07 as the same name")
  void everyReasonCodeIsPassedOn() {
    for (ModerationReasonCode code : ModerationReasonCode.values()) {
      JobPostingId j = h.newJob();
      h.jobPostings.posting(j, "ACTIVE");

      assertSuccess(
          h.bus.send(
              new ModerateJobPosting(j, ModerationDecision.SUSPEND, code, "reason", h.admin)));

      assertThat(h.calls.of("jobPostings.suspend").getLast().arg(2)).isEqualTo(code);
    }
    assertThat(h.calls.count("jobPostings.suspend"))
        .isEqualTo(ModerationReasonCode.values().length);
  }

  @Test
  @DisplayName(
      "T-BC14-A16 AC-BC14-19 AC-BC14-20 REINSTATE of a SUSPENDED posting: BC-07 reinstate(J, admin); the case has no reason code; the reason is kept in BC-14 (case and audit entry) and is not sent to BC-07")
  void reinstateKeepsTheReasonLocally() {
    h.jobPostings.posting(job, "SUSPENDED");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REINSTATE, null, "appeal accepted"));

    assertThat(h.calls.sequence()).containsExactly("jobPostings.reinstate");
    assertThat(h.calls.of("jobPostings.reinstate").get(0).args()).containsExactly(job, admin);
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.REINSTATE_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("appeal accepted");
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.decision()).isEqualTo(ModerationDecision.REINSTATE);
    assertThat(moderationCase.reasonCode()).isNull();
    assertThat(moderationCase.reason()).isEqualTo("appeal accepted");
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertSteps(result.result(), entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A16 AC-BC14-20 BC-07 answers JOB_POSTING_INVALID_TRANSITION to a reinstatement: the case and the audit entry are REJECTED with the code, the command is a Success")
  void rejectedReinstatement() {
    h.jobPostings.posting(job, "ACTIVE");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REINSTATE, null, "appeal accepted"));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(moderationCase.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    assertThat(moderationCase.auditEntryId()).isEqualTo(entry.id());
    assertSteps(result.result(), entry);
  }

  // ------------------------------------------------------------------ A15

  @Test
  @DisplayName(
      "T-BC14-A15 AC-BC14-18 INV-BC14-07 U08 a blank reason (null, empty, spaces) is BACK_OFFICE_REASON_REQUIRED for SUSPEND, REMOVE and REINSTATE alike; BC-07 is not called, no case and no audit entry are written")
  void blankReasonIsRejectedForEveryDecision() {
    h.jobPostings.posting(job, "SUSPENDED");

    for (String blank : java.util.Arrays.asList(null, "", " ", "\t")) {
      assertFailure(
          moderate(ModerationDecision.SUSPEND, CODE, blank),
          Codes.REASON_REQUIRED,
          ErrorKind.VALIDATION);
      assertFailure(
          moderate(ModerationDecision.REMOVE, CODE, blank),
          Codes.REASON_REQUIRED,
          ErrorKind.VALIDATION);
      assertFailure(
          moderate(ModerationDecision.REINSTATE, null, blank),
          Codes.REASON_REQUIRED,
          ErrorKind.VALIDATION);
    }

    assertThat(h.calls.size()).as("not even findPosting").isZero();
    assertThat(h.cases.size()).isZero();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A15 INV-BC14-07 the reason is limited to 1000 characters for all three decisions: 1001 is BACK_OFFICE_REASON_TOO_LONG before any owner call; 1000 is accepted")
  void reasonLengthBoundary() {
    h.jobPostings.posting(job, "SUSPENDED");
    String tooLong = "r".repeat(1001);

    assertFailure(
        moderate(ModerationDecision.SUSPEND, CODE, tooLong),
        Codes.REASON_TOO_LONG,
        ErrorKind.VALIDATION);
    assertFailure(
        moderate(ModerationDecision.REMOVE, CODE, tooLong),
        Codes.REASON_TOO_LONG,
        ErrorKind.VALIDATION);
    assertFailure(
        moderate(ModerationDecision.REINSTATE, null, tooLong),
        Codes.REASON_TOO_LONG,
        ErrorKind.VALIDATION);
    assertThat(h.calls.size()).isZero();

    assertSuccess(moderate(ModerationDecision.REINSTATE, null, "r".repeat(1000)));
    assertThat(h.cases.only().reason()).hasSize(1000);
  }

  @Test
  @DisplayName(
      "T-BC14-A15 Q-BC14-P02 a missing reason code is BACK_OFFICE_REASON_CODE_REQUIRED (VALIDATION) for SUSPEND and REMOVE; BC-07 is not called and nothing is written")
  void reasonCodeIsRequiredToSuspendAndRemove() {
    h.jobPostings.posting(job, "ACTIVE");

    assertFailure(
        moderate(ModerationDecision.SUSPEND, null, "fraud"),
        Codes.REASON_CODE_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(
        moderate(ModerationDecision.REMOVE, null, "fraud"),
        Codes.REASON_CODE_REQUIRED,
        ErrorKind.VALIDATION);

    assertThat(h.calls.size()).isZero();
    assertThat(h.cases.size()).isZero();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  // ------------------------------------------------------------------ A33, A34, A35, A45

  @Test
  @DisplayName(
      "T-BC14-A33 T-SAGA-ModerationAction-02 AC-BC14-18 AC-BC14-20 REMOVE of an ACTIVE posting: BC-07 is called findPosting, suspend(J, admin, code, note \"illegal\"), remove(J, admin, \"illegal\") in this order; ONE case (REMOVE, ACCEPTED, with the suspend entry id); two audit entries SUSPEND_JOB_POSTING and REMOVE_JOB_POSTING with one correlation id; two #38")
  void removeSuspendsFirst() {
    h.jobPostings.posting(job, "ACTIVE");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REMOVE, CODE, "illegal"));

    assertThat(h.calls.sequence())
        .containsExactly("jobPostings.findPosting", "jobPostings.suspend", "jobPostings.remove");
    assertThat(h.calls.of("jobPostings.suspend").get(0).args())
        .containsExactly(job, admin, CODE, "illegal");
    assertThat(h.calls.of("jobPostings.remove").get(0).args())
        .containsExactly(job, admin, "illegal");
    assertThat(h.audit.all()).hasSize(2);
    AdminAuditEntry suspend = h.audit.byAction(AdminAction.SUSPEND_JOB_POSTING).get(0);
    AdminAuditEntry remove = h.audit.byAction(AdminAction.REMOVE_JOB_POSTING).get(0);
    assertEntry(
        h,
        suspend,
        h.admin,
        AdminAction.SUSPEND_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.ACCEPTED);
    assertEntry(
        h,
        remove,
        h.admin,
        AdminAction.REMOVE_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.ACCEPTED);
    assertThat(suspend.correlationId()).isEqualTo(remove.correlationId());
    assertSteps(result.result(), suspend, remove);
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.id()).isEqualTo(result.moderationCaseId());
    assertThat(moderationCase.decision()).isEqualTo(ModerationDecision.REMOVE);
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(moderationCase.suspendAuditEntryId()).isEqualTo(suspend.id());
    assertThat(moderationCase.auditEntryId()).isEqualTo(remove.id());
    assertThat(moderationCase.reasonCode()).isEqualTo(CODE);
    assertThat(h.recorded()).hasSize(2);
    assertThat(h.jobPostings.statusOf(job)).isEqualTo("ARCHIVED");
  }

  @Test
  @DisplayName(
      "T-BC14-A34 AC-BC14-18 INV-BC14-13 REMOVE of an already SUSPENDED posting: only remove is called (no suspend), one audit entry, the case has no suspend entry id")
  void removeOfASuspendedPostingDoesNotSuspendAgain() {
    h.jobPostings.posting(job, "SUSPENDED");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REMOVE, CODE, "illegal"));

    assertThat(h.calls.sequence()).containsExactly("jobPostings.findPosting", "jobPostings.remove");
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.REMOVE_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.ACCEPTED);
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.suspendAuditEntryId()).isNull();
    assertThat(moderationCase.auditEntryId()).isEqualTo(entry.id());
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertSteps(result.result(), entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A35 T-SAGA-ModerationAction-02 AC-BC14-18 AC-BC14-20 REMOVE of an ACTIVE posting whose suspension BC-07 rejects (JOB_POSTING_INVALID_TRANSITION): remove is never called; the case is REJECTED with the code; exactly one audit entry (the suspension) REJECTED")
  void removeIsNeverCalledAfterARejectedSuspend() {
    h.jobPostings.posting(job, "ACTIVE");
    h.jobPostings.failing(
        "suspend", job, Error.invalidState(Codes.JOB_INVALID_TRANSITION, "Cannot suspend."));

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REMOVE, CODE, "illegal"));

    assertThat(h.calls.count("jobPostings.remove")).isZero();
    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.action()).isEqualTo(AdminAction.SUSPEND_JOB_POSTING);
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.decision()).isEqualTo(ModerationDecision.REMOVE);
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(moderationCase.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    assertSteps(result.result(), entry);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC14-A33 INV-BC14-12 the removal itself is rejected after an accepted suspension: both steps are audited (suspend ACCEPTED, remove REJECTED), one case REJECTED with the remove code and the suspend entry id")
  void removeRejectedAfterAnAcceptedSuspend() {
    h.jobPostings.posting(job, "ACTIVE");
    h.jobPostings.failing(
        "remove", job, Error.invalidState(Codes.JOB_INVALID_TRANSITION, "Cannot remove."));

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.REMOVE, CODE, "illegal"));

    AdminAuditEntry suspend = h.audit.byAction(AdminAction.SUSPEND_JOB_POSTING).get(0);
    AdminAuditEntry remove = h.audit.byAction(AdminAction.REMOVE_JOB_POSTING).get(0);
    assertThat(suspend.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(remove.outcome()).isEqualTo(ActionOutcome.REJECTED);
    ModerationCase moderationCase = h.cases.only();
    assertThat(moderationCase.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(moderationCase.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    assertThat(moderationCase.suspendAuditEntryId()).isEqualTo(suspend.id());
    assertThat(moderationCase.auditEntryId()).isEqualTo(remove.id());
    assertSteps(result.result(), suspend, remove);
  }

  @Test
  @DisplayName(
      "T-BC14-A33 REMOVE of a posting BC-07 does not know is BACK_OFFICE_POSTING_NOT_FOUND (NOT_FOUND) after findPosting; neither suspend nor remove is called and nothing is written")
  void removeOfAnUnknownPosting() {
    assertFailure(
        moderate(ModerationDecision.REMOVE, CODE, "illegal"),
        Codes.POSTING_NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.calls.sequence()).containsExactly("jobPostings.findPosting");
    assertThat(h.cases.size()).isZero();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A45 T-SAGA-ModerationAction-03 AC-BC14-20 the posting is already SUSPENDED and the admin suspends it again: BC-07 rejects with JOB_POSTING_INVALID_TRANSITION; the audit entry is REJECTED with that code, the case is REJECTED, the command is a Success carrying the entry id")
  void suspendOfASuspendedPostingIsAuditedRejected() {
    h.jobPostings.posting(job, "SUSPENDED");

    ModerationCaseResult result =
        assertSuccess(moderate(ModerationDecision.SUSPEND, CODE, "again"));

    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.SUSPEND_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        job.value().toString(),
        ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.JOB_INVALID_TRANSITION);
    assertThat(result.result().steps().get(0).auditEntryId()).isEqualTo(entry.id());
    assertThat(result.result().steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.INVALID_STATE);
    assertThat(h.cases.only().outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(h.recordedFor(entry).outcome()).isEqualTo("REJECTED");
  }

  // ------------------------------------------------------------------ A27

  @Test
  @DisplayName(
      "T-BC14-A27 AC-BC14-17 ListPostingsForModeration({ACTIVE, SUSPENDED}) lists the ACTIVE and SUSPENDED postings and not the PAUSED one; BC-07 got the status set; reading audits nothing")
  void listPostings() {
    JobPostingId active = h.jobPostings.posting(h.newJob(), "ACTIVE");
    JobPostingId paused = h.jobPostings.posting(h.newJob(), "PAUSED");
    JobPostingId suspended = h.jobPostings.posting(h.newJob(), "SUSPENDED");

    Page<PostingSummary> page =
        assertSuccess(
            h.bus.ask(
                new ListPostingsForModeration(Set.of("ACTIVE", "SUSPENDED"), 0, 20, h.admin)));

    assertThat(page.items())
        .extracting(PostingSummary::jobPostingId)
        .containsExactlyInAnyOrder(active, suspended);
    assertThat(page.items()).extracting(PostingSummary::jobPostingId).doesNotContain(paused);
    assertThat(page.totalItems()).isEqualTo(2);
    assertThat(h.calls.of("jobPostings.listPostings").get(0).args().get(0))
        .isEqualTo(Set.of("ACTIVE", "SUSPENDED"));
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A27 G4 paging of the posting list is validated (page -1, size 0, size 101) and a BC-07 outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE")
  void listPostingsPagingAndOutage() {
    assertFailure(
        h.bus.ask(new ListPostingsForModeration(Set.of(), -1, 20, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListPostingsForModeration(Set.of(), 0, 0, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListPostingsForModeration(Set.of(), 0, 101, h.admin)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertThat(h.calls.size()).isZero();

    h.jobPostings.failing("listPostings", Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));
    assertFailure(
        h.bus.ask(new ListPostingsForModeration(Set.of(), 0, 20, h.admin)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName(
      "T-BC14-A27 AC-BC14-17 GetPostingModerationHistory(J): BC-07's status history plus the moderation cases of J (here one SUSPEND case with its code and reason); an unknown posting is BACK_OFFICE_POSTING_NOT_FOUND")
  void postingHistory() {
    h.jobPostings.posting(job, "ACTIVE");
    Instant published = h.clock.instant().minus(Duration.ofDays(2));
    List<PostingStatusChange> history =
        List.of(
            new PostingStatusChange(1, "DRAFT", "ACTIVE", published, "USER", null),
            new PostingStatusChange(2, "ACTIVE", "SUSPENDED", h.clock.instant(), "ADMIN", null));
    h.jobPostings.history(job, history);
    assertSuccess(moderate(ModerationDecision.SUSPEND, CODE, "fraud"));

    PostingModerationView view =
        assertSuccess(h.bus.ask(new GetPostingModerationHistory(job, h.admin)));

    assertThat(view.jobPostingId()).isEqualTo(job);
    assertThat(view.statusHistory()).isEqualTo(history);
    assertThat(view.cases()).hasSize(1);
    ModerationCaseView caseView = view.cases().get(0);
    assertThat(caseView.id()).isEqualTo(h.cases.only().id());
    assertThat(caseView.decision()).isEqualTo(ModerationDecision.SUSPEND);
    assertThat(caseView.reasonCode()).isEqualTo(CODE);
    assertThat(caseView.reason()).isEqualTo("fraud");
    assertThat(caseView.outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(caseView.decidedAt()).isEqualTo(h.clock.instant());
    assertFailure(
        h.bus.ask(new GetPostingModerationHistory(h.newJob(), h.admin)),
        Codes.POSTING_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC14-A27 AC-BC14-17 a posting without any case shows its status history and an empty case list; cases of other postings are not shown")
  void historyShowsOnlyThePostingsOwnCases() {
    h.jobPostings.posting(job, "ACTIVE");
    JobPostingId other = h.jobPostings.posting(h.newJob(), "ACTIVE");
    assertSuccess(
        h.bus.send(
            new ModerateJobPosting(other, ModerationDecision.SUSPEND, CODE, "fraud", h.admin)));

    PostingModerationView view =
        assertSuccess(h.bus.ask(new GetPostingModerationHistory(job, h.admin)));

    assertThat(view.cases()).isEmpty();
  }
}
