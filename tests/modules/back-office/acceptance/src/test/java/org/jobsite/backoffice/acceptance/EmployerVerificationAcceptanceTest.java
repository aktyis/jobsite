package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.acceptance.support.FakeVerificationOfficerPort;
import org.jobsite.backoffice.application.command.ApproveEmployerVerification;
import org.jobsite.backoffice.application.command.GetVerificationDocumentUrl;
import org.jobsite.backoffice.application.command.MarkEmployerContacted;
import org.jobsite.backoffice.application.command.RejectEmployerVerification;
import org.jobsite.backoffice.application.command.ReturnToManualReview;
import org.jobsite.backoffice.application.command.RevokeEmployerVerification;
import org.jobsite.backoffice.application.query.GetVerificationCase;
import org.jobsite.backoffice.application.query.ListVerificationQueue;
import org.jobsite.backoffice.application.query.VerificationQueueItem;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.backoffice.domain.model.VerificationQueueEntry;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S3: employer verification (US-31, US-32 AC3): T-BC14-A01-A06, A28, A29, A36 and the
 * planner-added A47. The queue-age cases A42 and A43 are in {@link
 * VerificationQueueAgeAcceptanceTest}.
 */
class EmployerVerificationAcceptanceTest {

  private BackOfficeHarness h;
  private EmployerId employer;
  private UserAccountId officerUser;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    employer = h.newEmployer();
    officerUser = h.officer.userAccountId();
  }

  private Instant before(long minutes) {
    return h.clock.instant().minus(Duration.ofMinutes(minutes));
  }

  private String id(EmployerId e) {
    return e.value().toString();
  }

  // ------------------------------------------------------------------ A01, A02

  @Test
  @DisplayName(
      "T-BC14-A01 AC-BC14-02 AC-BC14-03 AC-BC14-04 AC-BC14-11 approve ACCEPTED by BC-05: the result is ACCEPTED, one audit entry (officer, action, employer, time) and one #38 are written; BC-05 received the officer's UserAccountId")
  void approveIsRoutedAndAudited() {
    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ApproveEmployerVerification(employer, h.officer)));

    assertThat(h.calls.of("verification.approve")).hasSize(1);
    assertThat(h.calls.of("verification.approve").get(0).args())
        .containsExactly(employer, officerUser);
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.officer,
        AdminAction.APPROVE_EMPLOYER_VERIFICATION,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isNull();
    assertSteps(result, entry);
    assertThat(result.steps().get(0).outcome()).isEqualTo(ActionOutcome.ACCEPTED);
    assertThat(h.recorded()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC14-A01 AC-BC14-02 an ADMIN may approve as well")
  void adminMayApprove() {
    assertSuccess(h.bus.send(new ApproveEmployerVerification(employer, h.admin)));

    assertEntry(
        h,
        h.audit.only(),
        h.admin,
        AdminAction.APPROVE_EMPLOYER_VERIFICATION,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertThat(h.calls.of("verification.approve").get(0).args())
        .containsExactly(employer, h.admin.userAccountId());
  }

  @Test
  @DisplayName(
      "T-BC14-A02 AC-BC14-04 AC-BC14-28 BC-05 answers EMPLOYER_VERIFICATION_INVALID_TRANSITION: the command is a Success whose step is REJECTED with that code and kind; the audit entry is stored REJECTED with the code, #38 says REJECTED; nothing is rolled back")
  void ownerRejectionIsAuditedNotRolledBack() {
    h.verification.failing(
        "approve",
        employer,
        Error.invalidState(Codes.EMP_INVALID_TRANSITION, "Not in manual review."));

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ApproveEmployerVerification(employer, h.officer)));

    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.officer,
        AdminAction.APPROVE_EMPLOYER_VERIFICATION,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.EMP_INVALID_TRANSITION);
    assertSteps(result, entry);
    assertThat(result.steps().get(0).ownerErrorKind()).isEqualTo(ErrorKind.INVALID_STATE);
    assertThat(h.recorded()).hasSize(1);
    assertThat(h.recorded().get(0).outcome()).isEqualTo("REJECTED");
  }

  // ------------------------------------------------------------------ A03

  @Test
  @DisplayName(
      "T-BC14-A03 AC-BC14-02 INV-BC14-07 a blank reason is BACK_OFFICE_REASON_REQUIRED (VALIDATION): null, empty, spaces and tabs; BC-05 is not called, nothing is audited or published")
  void blankReasonIsRejectedBeforeTheOwner() {
    for (String blank : java.util.Arrays.asList(null, "", "   ", "\t \n")) {
      assertFailure(
          h.bus.send(new RejectEmployerVerification(employer, blank, h.officer)),
          Codes.REASON_REQUIRED,
          ErrorKind.VALIDATION);
    }

    assertThat(h.calls.size()).as("no owner call at all").isZero();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A03 INV-BC14-07 U07 the reason is trimmed and limited to 1000 characters: 1000 (also padded with spaces) is accepted and stored trimmed, 1001 is BACK_OFFICE_REASON_TOO_LONG before any owner call")
  void reasonLengthBoundary() {
    String max = "r".repeat(1000);
    String tooLong = "r".repeat(1001);

    assertFailure(
        h.bus.send(new RejectEmployerVerification(employer, tooLong, h.officer)),
        Codes.REASON_TOO_LONG,
        ErrorKind.VALIDATION);
    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();

    assertSuccess(
        h.bus.send(new RejectEmployerVerification(employer, "  " + max + "  ", h.officer)));

    assertThat(h.audit.only().reason()).isEqualTo(max);
  }

  // ------------------------------------------------------------------ A04, A05

  @Test
  @DisplayName(
      "T-BC14-A04 AC-BC14-01 #21b for E: E waits in the queue PENDING with the reason and the time the event occurred (not the time it was processed); the same envelope delivered again leaves one entry")
  void failedVerificationEnqueues() {
    Instant occurred = before(90);
    var envelope =
        h.envelopeAt(
            occurred,
            new org.jobsite.employer.contracts.events.EmployerVerificationFailed(
                employer, "registry mismatch"));

    assertThat(h.deliver(BackOfficeHarness.ON_VERIFICATION_FAILED, envelope).isSuccess()).isTrue();
    assertThat(h.deliver(BackOfficeHarness.ON_VERIFICATION_FAILED, envelope).isSuccess()).isTrue();

    assertThat(h.queue.size()).isOne();
    VerificationQueueEntry entry = h.queue.find(employer).orElseThrow();
    assertThat(entry.state()).isEqualTo(QueueState.PENDING);
    assertThat(entry.reason()).isEqualTo("registry mismatch");
    assertThat(entry.enqueuedAt()).isEqualTo(occurred);
    assertThat(h.audit.size()).as("projecting an event is not an admin action").isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A05 AC-BC14-01 #21a for E removes E from the queue; #21a for an employer that is not queued is a Success that changes nothing")
  void verifiedRemovesFromQueue() {
    EmployerId other = h.newEmployer();
    h.enqueue(employer, before(30));
    h.enqueue(other, before(20));

    assertThat(h.verified(employer).isSuccess()).isTrue();

    assertThat(h.queue.contains(employer)).isFalse();
    assertThat(h.queue.contains(other)).isTrue();
    assertThat(h.verified(employer).isSuccess()).as("idempotent delete").isTrue();
    assertThat(h.queue.size()).isOne();
  }

  // ------------------------------------------------------------------ A06

  @Test
  @DisplayName(
      "T-BC14-A06 AC-BC14-02 AC-BC14-03 reject ACCEPTED: BC-05 got the officer and the reason, the queue entry is removed by BO (BC-05, not BO, publishes #49: BO publishes only #38)")
  void acceptedRejectRemovesFromQueue() {
    h.enqueue(employer, before(30));
    h.events.clear();

    CompositeAdminActionResult result =
        assertSuccess(
            h.bus.send(new RejectEmployerVerification(employer, "documents forged", h.officer)));

    assertThat(h.calls.of("verification.reject").get(0).args())
        .containsExactly(employer, officerUser, "documents forged");
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.officer,
        AdminAction.REJECT_EMPLOYER_VERIFICATION,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("documents forged");
    assertSteps(result, entry);
    assertThat(h.queue.contains(employer)).isFalse();
    assertThat(h.events.events())
        .hasSize(1)
        .allMatch(e -> e.getClass().getSimpleName().equals("ModerationActionRecorded"));
  }

  @Test
  @DisplayName(
      "T-BC14-A06 AC-BC14-02 reject REJECTED by BC-05: the employer stays in the queue unchanged")
  void rejectedRejectKeepsTheEntry() {
    h.enqueue(employer, before(30));
    h.verification.failing(
        "reject", employer, Error.invalidState(Codes.EMP_INVALID_TRANSITION, "No."));

    CompositeAdminActionResult result =
        assertSuccess(
            h.bus.send(new RejectEmployerVerification(employer, "documents forged", h.officer)));

    assertThat(result.steps().get(0).outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(h.queue.contains(employer)).isTrue();
    assertThat(h.queue.find(employer).orElseThrow().state()).isEqualTo(QueueState.PENDING);
  }

  @Test
  @DisplayName(
      "T-BC14-A06 AC-BC14-02 AC-BC14-03 mark contacted ACCEPTED: the entry is CONTACTED by this officer at this time; BC-05 got the note")
  void acceptedContactMarksContacted() {
    h.enqueue(employer, before(30));

    CompositeAdminActionResult result =
        assertSuccess(
            h.bus.send(new MarkEmployerContacted(employer, "phoned the owner", h.officer)));

    VerificationQueueEntry entry = h.queue.find(employer).orElseThrow();
    assertThat(entry.state()).isEqualTo(QueueState.CONTACTED);
    assertThat(entry.lastOfficerId()).isEqualTo(BackOfficeHarness.adminOf(h.officer));
    assertThat(entry.lastActionAt()).isEqualTo(h.clock.instant());
    assertThat(h.calls.of("verification.markContacted").get(0).args())
        .containsExactly(employer, officerUser, "phoned the owner");
    AdminAuditEntry audit = h.audit.only();
    assertEntry(
        h,
        audit,
        h.officer,
        AdminAction.MARK_EMPLOYER_CONTACTED,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertSteps(result, audit);
  }

  @Test
  @DisplayName(
      "T-BC14-A06 mark contacted REJECTED by BC-05: the entry stays PENDING and no officer is recorded")
  void rejectedContactKeepsPending() {
    h.enqueue(employer, before(30));
    h.verification.failing(
        "markContacted", employer, Error.invalidState(Codes.EMP_INVALID_TRANSITION, "No."));

    assertSuccess(h.bus.send(new MarkEmployerContacted(employer, "phoned", h.officer)));

    VerificationQueueEntry entry = h.queue.find(employer).orElseThrow();
    assertThat(entry.state()).isEqualTo(QueueState.PENDING);
    assertThat(entry.lastOfficerId()).isNull();
    assertThat(h.audit.only().outcome()).isEqualTo(ActionOutcome.REJECTED);
  }

  // ------------------------------------------------------------------ A29

  @Test
  @DisplayName(
      "T-BC14-A29 AC-BC14-02 AC-BC14-04 a CONTACTED case returned to manual review ACCEPTED goes back to PENDING and is audited RETURN_EMPLOYER_TO_MANUAL_REVIEW")
  void returnToReview() {
    h.enqueue(employer, before(30));
    assertSuccess(h.bus.send(new MarkEmployerContacted(employer, "phoned", h.officer)));
    h.events.clear();

    CompositeAdminActionResult result =
        assertSuccess(h.bus.send(new ReturnToManualReview(employer, h.officer)));

    assertThat(h.queue.find(employer).orElseThrow().state()).isEqualTo(QueueState.PENDING);
    assertThat(h.calls.of("verification.returnToManualReview").get(0).args())
        .containsExactly(employer, officerUser);
    AdminAuditEntry entry = h.audit.byAction(AdminAction.RETURN_EMPLOYER_TO_MANUAL_REVIEW).get(0);
    assertEntry(
        h,
        entry,
        h.officer,
        AdminAction.RETURN_EMPLOYER_TO_MANUAL_REVIEW,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertSteps(result, entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A29 AC-BC14-04 return to manual review REJECTED (EMPLOYER_VERIFICATION_INVALID_TRANSITION): the queue entry stays CONTACTED and the audit entry is REJECTED with the code")
  void rejectedReturnKeepsContacted() {
    h.enqueue(employer, before(30));
    assertSuccess(h.bus.send(new MarkEmployerContacted(employer, "phoned", h.officer)));
    h.verification.failing(
        "returnToManualReview", employer, Error.invalidState(Codes.EMP_INVALID_TRANSITION, "No."));

    assertSuccess(h.bus.send(new ReturnToManualReview(employer, h.officer)));

    assertThat(h.queue.find(employer).orElseThrow().state()).isEqualTo(QueueState.CONTACTED);
    AdminAuditEntry entry = h.audit.byAction(AdminAction.RETURN_EMPLOYER_TO_MANUAL_REVIEW).get(0);
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.EMP_INVALID_TRANSITION);
  }

  // ------------------------------------------------------------------ A28

  @Test
  @DisplayName(
      "T-BC14-A28 AC-BC14-27 AC-BC14-04 RevokeEmployerVerification by officer V with reason \"registry mismatch\": BC-05 revokeVerification(E, UserAccountId(V), reason) through the employer admin port; audited REVOKE_EMPLOYER_VERIFICATION; one #38")
  void revokeIsRoutedWithTheOfficer() {
    CompositeAdminActionResult result =
        assertSuccess(
            h.bus.send(new RevokeEmployerVerification(employer, "registry mismatch", h.officer)));

    assertThat(h.calls.of("employers.revokeVerification")).hasSize(1);
    assertThat(h.calls.of("employers.revokeVerification").get(0).args())
        .containsExactly(employer, officerUser, "registry mismatch");
    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.officer,
        AdminAction.REVOKE_EMPLOYER_VERIFICATION,
        AuditTargetType.EMPLOYER,
        id(employer),
        ActionOutcome.ACCEPTED);
    assertThat(entry.reason()).isEqualTo("registry mismatch");
    assertSteps(result, entry);
  }

  @Test
  @DisplayName(
      "T-BC14-A28 AC-BC14-27 INV-BC14-07 a blank reason is BACK_OFFICE_REASON_REQUIRED and BC-05 is not called; an ADMIN may revoke too")
  void revokeNeedsAReason() {
    assertFailure(
        h.bus.send(new RevokeEmployerVerification(employer, "  ", h.officer)),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertThat(h.calls.size()).isZero();
    assertThat(h.audit.size()).isZero();

    assertSuccess(h.bus.send(new RevokeEmployerVerification(employer, "fraud", h.admin)));
    assertThat(h.calls.of("employers.revokeVerification").get(0).args())
        .containsExactly(employer, h.admin.userAccountId(), "fraud");
  }

  @Test
  @DisplayName(
      "T-BC14-A28 AC-BC14-04 BC-05 answers EMPLOYER_INVALID_TRANSITION (not verified): the revocation is audited REJECTED with the code")
  void revokeRejectedByOwner() {
    h.employers.failing(
        "revokeVerification",
        employer,
        Error.invalidState(Codes.EMPLOYER_INVALID_TRANSITION, "Not verified."));

    CompositeAdminActionResult result =
        assertSuccess(
            h.bus.send(new RevokeEmployerVerification(employer, "registry mismatch", h.officer)));

    AdminAuditEntry entry = h.audit.only();
    assertThat(entry.outcome()).isEqualTo(ActionOutcome.REJECTED);
    assertThat(entry.ownerErrorCode()).isEqualTo(Codes.EMPLOYER_INVALID_TRANSITION);
    assertSteps(result, entry);
  }

  // ------------------------------------------------------------------ A36

  @Test
  @DisplayName(
      "T-BC14-A36 AC-BC14-01 GetVerificationDocumentUrl for a queued employer returns the BC-05 URL; BC-05 got the officer as UserAccountId; no audit entry and no event (nothing is written)")
  void documentUrl() {
    h.enqueue(employer, before(30));
    DocumentId doc = h.newDocument();
    h.events.clear();

    URI url = assertSuccess(h.bus.send(new GetVerificationDocumentUrl(employer, doc, h.officer)));

    assertThat(url).isEqualTo(FakeVerificationOfficerPort.urlOf(doc));
    assertThat(h.calls.of("verification.documentUrl").get(0).args())
        .containsExactly(employer, doc, officerUser);
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A36 AC-BC14-01 an employer that is not in the queue is BACK_OFFICE_NOT_IN_QUEUE (NOT_FOUND) and BC-05 is not asked for a URL")
  void documentUrlOfAnEmployerNotInTheQueue() {
    assertFailure(
        h.bus.send(new GetVerificationDocumentUrl(employer, h.newDocument(), h.officer)),
        Codes.NOT_IN_QUEUE,
        ErrorKind.NOT_FOUND);

    assertThat(h.calls.count("verification.documentUrl")).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A36 AC-BC14-01 BC-05's own errors are passed through unchanged: EMPLOYER_DOCUMENT_NOT_FOUND (NOT_FOUND) and an outage BACK_OFFICE_UPSTREAM_UNAVAILABLE (UNAVAILABLE)")
  void documentUrlOwnerErrors() {
    h.enqueue(employer, before(30));
    DocumentId missing = h.newDocument();
    h.verification.failing(
        "documentUrl", missing, Error.notFound(Codes.EMP_DOCUMENT_NOT_FOUND, "No such document."));
    DocumentId down = h.newDocument();
    h.verification.failing(
        "documentUrl", down, Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Store down."));

    assertFailure(
        h.bus.send(new GetVerificationDocumentUrl(employer, missing, h.officer)),
        Codes.EMP_DOCUMENT_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new GetVerificationDocumentUrl(employer, down, h.officer)),
        Codes.UPSTREAM_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
    assertThat(h.audit.size()).isZero();
  }

  // ------------------------------------------------------------------ queue queries (AC-01)

  @Test
  @DisplayName(
      "T-BC14-A04 AC-BC14-01 ListVerificationQueue lists oldest first whatever the order #21b arrived in; the state filter and the paging apply; the page reports the total")
  void queueIsOldestFirst() {
    EmployerId e1 = h.newEmployer();
    EmployerId e2 = h.newEmployer();
    EmployerId e3 = h.newEmployer();
    h.enqueue(e3, before(60));
    h.enqueue(e1, before(180));
    h.enqueue(e2, before(120));
    assertSuccess(h.bus.send(new MarkEmployerContacted(e2, "phoned", h.officer)));

    Page<VerificationQueueItem> all =
        assertSuccess(h.bus.ask(new ListVerificationQueue(null, 0, 20, h.officer)));
    Page<VerificationQueueItem> contacted =
        assertSuccess(h.bus.ask(new ListVerificationQueue(QueueState.CONTACTED, 0, 20, h.officer)));
    Page<VerificationQueueItem> secondPage =
        assertSuccess(h.bus.ask(new ListVerificationQueue(null, 1, 2, h.officer)));

    assertThat(all.items())
        .extracting(VerificationQueueItem::employerId)
        .containsExactly(e1, e2, e3);
    assertThat(all.items().get(0).enqueuedAt()).isEqualTo(before(180));
    assertThat(all.items().get(0).reason()).isEqualTo("auto-check failed");
    assertThat(all.items().get(0).state()).isEqualTo(QueueState.PENDING);
    assertThat(all.totalItems()).isEqualTo(3);
    assertThat(contacted.items()).extracting(VerificationQueueItem::employerId).containsExactly(e2);
    assertThat(contacted.items().get(0).state()).isEqualTo(QueueState.CONTACTED);
    assertThat(secondPage.items())
        .extracting(VerificationQueueItem::employerId)
        .containsExactly(e3);
    assertThat(secondPage.totalItems()).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-BC14-A04 G4 paging of the queue is validated (page -1, size 0, size 101 are BACK_OFFICE_INVALID_PAGE)")
  void queuePagingIsValidated() {
    assertFailure(
        h.bus.ask(new ListVerificationQueue(null, -1, 20, h.officer)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListVerificationQueue(null, 0, 0, h.officer)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertFailure(
        h.bus.ask(new ListVerificationQueue(null, 0, 101, h.officer)),
        Codes.INVALID_PAGE,
        ErrorKind.VALIDATION);
    assertSuccess(h.bus.ask(new ListVerificationQueue(null, 0, 100, h.officer)));
  }

  @Test
  @DisplayName(
      "T-BC14-A36 AC-BC14-01 GetVerificationCase opens a queued case with its details and documents as BC-05 reports them; an employer that is not queued is BACK_OFFICE_NOT_IN_QUEUE; a BC-05 outage is BACK_OFFICE_UPSTREAM_UNAVAILABLE")
  void openCase() {
    h.enqueue(employer, before(30));

    VerificationCase found = assertSuccess(h.bus.ask(new GetVerificationCase(employer, h.officer)));

    assertThat(found)
        .isEqualTo(
            FakeVerificationOfficerPort.openCase(employer, new DocumentId(employer.value())));
    assertFailure(
        h.bus.ask(new GetVerificationCase(h.newEmployer(), h.officer)),
        Codes.NOT_IN_QUEUE,
        ErrorKind.NOT_FOUND);

    h.verification.failing(
        "findOpenCase", employer, Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));
    Result<VerificationCase> outage = h.bus.ask(new GetVerificationCase(employer, h.officer));
    assertFailure(outage, Codes.UPSTREAM_UNAVAILABLE, ErrorKind.UNAVAILABLE);
  }

  // ------------------------------------------------------------------ A47

  @Test
  @DisplayName(
      "T-BC14-A47 Q-BC14-P08 a stale #21b (BC-05 has no open case: the employer was verified or rejected meanwhile) is a Success that queues nothing and writes no audit entry")
  void staleFailureIsIgnored() {
    h.verification.noOpenCase(employer);

    Result<Void> result = h.verificationFailed(employer, "late", before(10));

    assertThat(result.isSuccess()).isTrue();
    assertThat(h.queue.contains(employer)).isFalse();
    assertThat(h.calls.count("verification.findOpenCase")).isOne();
    assertThat(h.audit.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-A47 Q-BC14-P08 when BC-05 cannot be asked (UNAVAILABLE) the delivery fails with an UNAVAILABLE Failure so the inbox retries; nothing is queued; the retry after recovery queues the employer")
  void unavailableOwnerMakesTheInboxRetry() {
    h.verification.failing(
        "findOpenCase", employer, Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "Down."));

    Result<Void> first = h.verificationFailed(employer, "late", before(10));

    assertThat(first.isFailure()).isTrue();
    assertThat(first.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(h.queue.contains(employer)).isFalse();

    h.verification.heal();
    Result<Void> retry = h.verificationFailed(employer, "late", before(10));

    assertThat(retry.isSuccess()).isTrue();
    assertThat(h.queue.contains(employer)).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC14-A47 AC-BC14-01 with an open case in BC-05 (the default of the fake) a #21b queues the employer after asking BC-05 for the case of this employer")
  void openCaseIsAskedForTheRightEmployer() {
    h.enqueue(employer, before(10));

    assertThat(h.calls.of("verification.findOpenCase").get(0).args()).containsExactly(employer);
    List<String> sequence = h.calls.sequence();
    assertThat(sequence).containsExactly("verification.findOpenCase");
  }
}
