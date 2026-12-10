package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.OFFICER;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.signedUrlOf;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.contracts.events.EmployerVerificationRejected;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.employer.domain.model.DecisionType;
import org.jobsite.employer.domain.model.VerificationDecision;
import org.jobsite.employer.domain.model.VerificationMethod;
import org.jobsite.employer.domain.model.VerificationRequest;
import org.jobsite.employer.domain.model.VerificationState;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 (SAGA) — officer decisions through {@code VerificationOfficerCommands} (two top-level
 * sends: transition, then SyncEmployerVerificationStatus), the case reader and document URLs
 * (package §9.3, §14.1 step 7; Saga §3 SAGA-EV-3 part 2).
 */
@Tag("BC-05")
class OfficerDecisionAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  @Test
  @DisplayName(
      "T-BC05-A09 T-SAGA-EmployerVerification-06 AC-BC05-14 AC-BC05-15 AC-BC05-35 approve, employer ACTIVE: request VERIFIED, decision APPROVED (officer, time), employer VERIFIED MANUAL after the second send, exactly one #21a")
  void approveActive() {
    Registered r = h.givenManualReview("C-1001");
    h.clock.advance(Duration.ofHours(2));
    Instant at = h.clock.instant();

    assertSuccess(h.officer.approve(r.employerId(), OFFICER));

    VerificationRequest req = h.latestRequest(r.employerId());
    assertThat(req.state()).isEqualTo(VerificationState.VERIFIED);
    assertThat(req.decisions()).hasSize(1);
    VerificationDecision d = req.decisions().get(0);
    assertThat(d.officerId()).isEqualTo(OFFICER);
    assertThat(d.decision()).isEqualTo(DecisionType.APPROVED);
    assertThat(d.at()).isEqualTo(at);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertThat(h.employer(r.employerId()).verificationMethod())
        .isEqualTo(VerificationMethod.MANUAL);
    assertThat(h.events(EmployerVerified.class, r.employerId()))
        .containsExactly(new EmployerVerified(r.employerId(), "MANUAL", at));
    assertThat(h.verificationReader.findOpenCase(r.employerId())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A09 T-SAGA-EmployerVerification-06 AC-BC05-36 INV-03 approve while the employer is BANNED / DEACTIVATED -> EMPLOYER_NOT_ACTIVE; request stays MANUAL_REVIEW with no decision, no event")
  void approveNotActive() {
    Registered banned = h.givenManualReview("C-1002");
    assertSuccess(h.adminCommands.ban(banned.employerId(), EmployerHarness.ADMIN, "fraud"));
    Registered deactivated = h.givenManualReview("C-1003");
    assertSuccess(
        h.adminCommands.deactivate(deactivated.employerId(), EmployerHarness.ADMIN, "closed"));

    for (Registered r : List.of(banned, deactivated)) {
      List<IntegrationEvent> before = h.eventsFor(r.employerId());

      assertFailure(
          h.officer.approve(r.employerId(), OFFICER), Codes.NOT_ACTIVE, ErrorKind.INVALID_STATE);

      assertThat(h.openCase(r.employerId()).state()).isEqualTo("MANUAL_REVIEW");
      assertThat(h.latestRequest(r.employerId()).decisions()).isEmpty();
      assertThat(h.eventsFor(r.employerId())).isEqualTo(before);
      assertThat(h.employer(r.employerId()).verificationStatus())
          .isEqualTo(VerificationStatus.PENDING);
    }
  }

  @Test
  @DisplayName(
      "T-BC05-A10 T-SAGA-EmployerVerification-07 AC-BC05-14 AC-BC05-26 reject \"docs invalid\": request REJECTED with the reason stored, #49 {E, reason, rejectedAt}, employer UNVERIFIED after the sync; blank reason -> EMPLOYER_VERIFICATION_REASON_REQUIRED (Q-BC05-P09)")
  void reject() {
    Registered blank = h.givenManualReview("C-2001");
    assertFailure(
        h.officer.reject(blank.employerId(), OFFICER, "   "),
        Codes.VERIFICATION_REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertThat(h.openCase(blank.employerId()).state()).isEqualTo("MANUAL_REVIEW");
    assertThat(h.events(EmployerVerificationRejected.class, blank.employerId())).isEmpty();

    Registered r = h.givenManualReview("C-2002");
    h.clock.advance(Duration.ofDays(1));
    Instant at = h.clock.instant();

    assertSuccess(h.officer.reject(r.employerId(), OFFICER, "docs invalid"));

    VerificationRequest req = h.latestRequest(r.employerId());
    assertThat(req.state()).isEqualTo(VerificationState.REJECTED);
    assertThat(req.decisions())
        .singleElement()
        .satisfies(d -> {
          assertThat(d.decision()).isEqualTo(DecisionType.REJECTED);
          assertThat(d.reason()).isEqualTo("docs invalid");
          assertThat(d.officerId()).isEqualTo(OFFICER);
          assertThat(d.at()).isEqualTo(at);
        });
    assertThat(h.events(EmployerVerificationRejected.class, r.employerId()))
        .containsExactly(new EmployerVerificationRejected(r.employerId(), "docs invalid", at));
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(h.events(EmployerVerified.class, r.employerId())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A27 AC-BC05-13 AC-BC05-15 markContacted(note) -> CONTACTED, then returnToManualReview -> MANUAL_REVIEW; decisions CONTACTED (reason = note) and RETURNED_TO_REVIEW with officer and time")
  void contactedAndReturned() {
    Registered r = h.givenManualReview("C-3001");
    Instant t1 = h.clock.instant();

    assertSuccess(h.officer.markContacted(r.employerId(), OFFICER, "called the owner"));
    assertThat(h.openCase(r.employerId()).state()).isEqualTo("CONTACTED");
    h.clock.advance(Duration.ofHours(1));
    Instant t2 = h.clock.instant();
    assertSuccess(h.officer.returnToManualReview(r.employerId(), OFFICER));

    VerificationCaseView c = h.openCase(r.employerId());
    assertThat(c.state()).isEqualTo("MANUAL_REVIEW");
    assertThat(c.decisions()).hasSize(2);
    assertThat(c.decisions().get(0).decision()).isEqualTo("CONTACTED");
    assertThat(c.decisions().get(0).reason()).isEqualTo("called the owner");
    assertThat(c.decisions().get(0).officerId()).isEqualTo(OFFICER);
    assertThat(c.decisions().get(0).at()).isEqualTo(t1);
    assertThat(c.decisions().get(1).decision()).isEqualTo("RETURNED_TO_REVIEW");
    assertThat(c.decisions().get(1).at()).isEqualTo(t2);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
  }

  @Test
  @DisplayName(
      "AC-BC05-13 approve from CONTACTED is allowed (VERIFIED, #21a); reject from CONTACTED is allowed (#49)")
  void decisionsFromContacted() {
    Registered a = h.givenManualReview("C-3002");
    assertSuccess(h.officer.markContacted(a.employerId(), OFFICER, "note"));
    assertSuccess(h.officer.approve(a.employerId(), OFFICER));
    assertThat(h.events(EmployerVerified.class, a.employerId())).hasSize(1);

    Registered b = h.givenManualReview("C-3003");
    assertSuccess(h.officer.markContacted(b.employerId(), OFFICER, "note"));
    assertSuccess(h.officer.reject(b.employerId(), OFFICER, "no answer"));
    assertThat(h.events(EmployerVerificationRejected.class, b.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC05-13 invalid transitions: approve in AUTO_CHECK_PENDING, returnToManualReview in MANUAL_REVIEW, markContacted in CONTACTED -> EMPLOYER_VERIFICATION_INVALID_TRANSITION; no open request -> _VERIFICATION_NOT_FOUND (or _INVALID_TRANSITION on the closed one)")
  void invalidTransitions() {
    Registered pending = h.givenOpenRequest("C-4001");
    assertFailure(
        h.officer.approve(pending.employerId(), OFFICER),
        Codes.VERIFICATION_INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);

    Registered review = h.givenManualReview("C-4002");
    assertFailure(
        h.officer.returnToManualReview(review.employerId(), OFFICER),
        Codes.VERIFICATION_INVALID_TRANSITION);
    assertSuccess(h.officer.markContacted(review.employerId(), OFFICER, "n"));
    assertFailure(
        h.officer.markContacted(review.employerId(), OFFICER, "again"),
        Codes.VERIFICATION_INVALID_TRANSITION);

    Registered none = h.givenActive("C-4003");
    assertFailure(
        h.officer.approve(none.employerId(), OFFICER),
        Codes.VERIFICATION_NOT_FOUND,
        ErrorKind.NOT_FOUND);

    Registered closed = h.givenVerified("C-4004");
    Result<Void> again = h.officer.reject(closed.employerId(), OFFICER, "late");
    assertThat(again.isFailure()).isTrue();
    assertThat(again.error().code())
        .isIn(Codes.VERIFICATION_NOT_FOUND, Codes.VERIFICATION_INVALID_TRANSITION);
    assertThat(h.events(EmployerVerificationRejected.class, closed.employerId())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A21 AC-BC05-12 AC-BC05-23 findOpenCase gives the submitted details, auto-check results, documents, decisions and openedAt; documentUrl gives a 5 min signed URL for a document of E only")
  void openCaseAndDocumentUrl() {
    Instant openedAt = h.clock.instant();
    Registered r = h.givenManualReview("C-5001");
    Registered other = h.givenActive("C-5002");
    DocumentId d = h.givenDocument(r, "Registration certificate");
    DocumentId foreign = h.givenDocument(other, "Other certificate");

    VerificationCaseView c = h.openCase(r.employerId());
    assertThat(c.employerId()).isEqualTo(r.employerId());
    assertThat(c.verificationRequestId()).isEqualTo(h.latestRequest(r.employerId()).id().value());
    assertThat(c.state()).isEqualTo("MANUAL_REVIEW");
    assertThat(c.companyName()).isEqualTo(EmployerHarness.COMPANY_NAME);
    assertThat(c.companyId()).isEqualTo("C-5001");
    assertThat(c.registrationNumber()).isEqualTo("REG-C-5001");
    assertThat(c.vatNumber()).isEqualTo("VAT-C-5001");
    assertThat(c.email()).isEqualTo(h.iam.lastCreatedFor(r.owner()).email());
    assertThat(c.mobile()).isEqualTo(h.iam.lastCreatedFor(r.owner()).mobile());
    assertThat(c.autoCheckResult()).containsEntry("registrationNumber", "UNAVAILABLE");
    assertThat(c.documents())
        .containsExactly(
            new CompanyDocumentView(
                d, "REGISTRATION_CERTIFICATE", "Registration certificate", openedAt));
    assertThat(c.decisions()).isEmpty();
    assertThat(c.openedAt()).isEqualTo(openedAt);

    assertThat(assertSuccess(h.verificationReader.documentUrl(r.employerId(), d, OFFICER)))
        .isEqualTo(signedUrlOf(d, Duration.ofMinutes(5)));
    assertFailure(
        h.verificationReader.documentUrl(r.employerId(), foreign, OFFICER),
        Codes.DOCUMENT_NOT_FOUND,
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.verificationReader.documentUrl(
            r.employerId(), new DocumentId(UUID.randomUUID()), OFFICER),
        Codes.DOCUMENT_NOT_FOUND);

    h.documents.failSignedUrls(Error.unavailable(Codes.DOCUMENT_STORE_UNAVAILABLE, "down"));
    assertFailure(
        h.verificationReader.documentUrl(r.employerId(), d, OFFICER),
        Codes.DOCUMENT_STORE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("AC-BC05-12 findOpenCase is empty for an employer without an open request")
  void noOpenCase() {
    Registered r = h.givenActive("C-5003");

    assertThat(h.verificationReader.findOpenCase(r.employerId())).isEmpty();
    assertThat(h.verificationReader.findOpenCase(new EmployerId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-35 SyncEmployerVerificationStatus repeated after an approval changes nothing and publishes nothing; unknown employer -> EMPLOYER_NOT_FOUND")
  void syncIsIdempotent() {
    Registered r = h.givenVerified("C-6001");
    List<IntegrationEvent> before = h.events.events();

    assertSuccess(h.bus.send(new SyncEmployerVerificationStatusCommand(r.employerId())));
    assertSuccess(h.bus.send(new SyncEmployerVerificationStatusCommand(r.employerId())));

    assertThat(h.events.events()).isEqualTo(before);
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertFailure(
        h.bus.send(new SyncEmployerVerificationStatusCommand(new EmployerId(UUID.randomUUID()))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC05-35 sync with an open request sets PENDING (state-based): after a rejection, RequestReverification + sync -> PENDING, no event")
  void syncOpenRequestPending() {
    Registered r = h.givenManualReview("C-6002");
    assertSuccess(h.officer.reject(r.employerId(), OFFICER, "docs invalid"));
    assertSuccess(h.verificationProcess.requestReverification(r.employerId(), r.ownerActor()));
    List<IntegrationEvent> before = h.events.events();

    assertSuccess(h.bus.send(new SyncEmployerVerificationStatusCommand(r.employerId())));

    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertThat(h.events.events()).isEqualTo(before);
  }
}
