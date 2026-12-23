package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.bytes;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.MB;
import static org.jobsite.employer.acceptance.support.FakeDocumentStore.signedUrlOf;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.command.DeleteCompanyDocumentCommand;
import org.jobsite.employer.application.command.IssueCompanyDocumentUrlCommand;
import org.jobsite.employer.application.command.ReplaceCompanyDocumentCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.application.query.ListCompanyDocumentsQuery;
import org.jobsite.employer.contracts.api.CompanyDocumentView;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.CompanyFilePurpose;
import org.jobsite.employer.domain.model.MembershipRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — company documents, readable by the OWNER of the employer, ADMIN and
 * VERIFICATION_OFFICER only (INV-04, G-XQ-34, Q-BC05-P05, Q-BC05-P13).
 */
@Tag("BC-05")
class CompanyDocumentsAcceptanceTest {

  private static final Duration TTL = Duration.ofMinutes(5);

  private final EmployerHarness h = new EmployerHarness();

  private Result<List<CompanyDocumentView>> list(Registered r, Actor actor) {
    return h.bus.ask(new ListCompanyDocumentsQuery(r.employerId(), actor));
  }

  private Result<URI> url(Registered r, DocumentId d, Actor actor) {
    return h.bus.send(new IssueCompanyDocumentUrlCommand(r.employerId(), d, actor));
  }

  @Test
  @DisplayName(
      "AC-BC05-21 the OWNER uploads (purpose DOCUMENT), lists, gets a signed URL (TTL 5 min), replaces and deletes a company document")
  void ownerLifecycle() {
    Registered r = h.givenActive("C-1001");

    DocumentId d =
        assertSuccess(
            h.bus.send(
                new UploadCompanyDocumentCommand(
                    r.employerId(),
                    CompanyDocumentType.REGISTRATION_CERTIFICATE,
                    "Registration certificate",
                    "application/pdf",
                    MB,
                    bytes(16),
                    r.ownerActor())));
    assertThat(h.documents.stored().get(0).purpose()).isEqualTo(CompanyFilePurpose.DOCUMENT);
    assertThat(h.documents.stored().get(0).owner()).isEqualTo(r.employerId());
    assertThat(assertSuccess(list(r, r.ownerActor())))
        .containsExactly(
            new CompanyDocumentView(
                d, "REGISTRATION_CERTIFICATE", "Registration certificate", h.clock.instant()));

    assertThat(assertSuccess(url(r, d, r.ownerActor()))).isEqualTo(signedUrlOf(d, TTL));
    assertThat(h.documents.signedUrlRequests()).last().extracting(x -> x.ttl()).isEqualTo(TTL);

    DocumentId d2 =
        assertSuccess(
            h.bus.send(
                new ReplaceCompanyDocumentCommand(
                    r.employerId(),
                    d,
                    "cert-v2.pdf",
                    "application/pdf",
                    MB,
                    bytes(16),
                    r.ownerActor())));
    assertThat(d2).isNotEqualTo(d);
    assertThat(h.documents.deleted()).containsExactly(d);
    assertThat(assertSuccess(list(r, r.ownerActor())))
        .extracting(CompanyDocumentView::documentId)
        .containsExactly(d2);

    assertSuccess(h.bus.send(new DeleteCompanyDocumentCommand(r.employerId(), d2, r.ownerActor())));
    assertThat(assertSuccess(list(r, r.ownerActor()))).isEmpty();
    assertThat(h.documents.deleted()).containsExactly(d, d2);
  }

  @Test
  @DisplayName(
      "T-BC05-A15 AC-BC05-22 GetCompanyDocumentUrl: OWNER of E -> signed URL; RECRUITER of E -> EMPLOYER_FORBIDDEN; JOB_SEEKER -> EMPLOYER_FORBIDDEN")
  void documentUrlAccess() {
    Registered r = h.givenActive("C-2001");
    DocumentId d = h.givenDocument(r, "cert");
    Actor recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));

    assertThat(assertSuccess(url(r, d, r.ownerActor()))).isEqualTo(signedUrlOf(d, TTL));
    assertFailure(url(r, d, recruiter), Codes.FORBIDDEN, ErrorKind.FORBIDDEN);
    assertFailure(
        url(r, d, TestActors.jobSeeker(h.newUser())), Codes.FORBIDDEN, ErrorKind.FORBIDDEN);
  }

  @Test
  @DisplayName(
      "AC-BC05-22 INV-04 list and URL: ADMIN and VERIFICATION_OFFICER succeed; RECRUITER, JOB_SEEKER, GUEST and the OWNER of another employer are refused")
  void accessMatrix() {
    Registered r = h.givenActive("C-2002");
    Registered other = h.givenActive("C-2003");
    DocumentId d = h.givenDocument(r, "cert");
    Actor recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));

    for (Actor staff : List.of(TestActors.admin(true), TestActors.verificationOfficer(true))) {
      assertThat(assertSuccess(list(r, staff)))
          .extracting(CompanyDocumentView::documentId)
          .containsExactly(d);
      assertSuccess(url(r, d, staff));
    }
    for (Actor refused :
        List.of(
            recruiter, TestActors.jobSeeker(h.newUser()), TestActors.guest(), other.ownerActor())) {
      Result<List<CompanyDocumentView>> listed = list(r, refused);
      assertThat(listed.isFailure()).as("list as %s", refused).isTrue();
      assertThat(listed.error().kind()).isIn(ErrorKind.FORBIDDEN, ErrorKind.UNAUTHENTICATED);
      Result<URI> signed = url(r, d, refused);
      assertThat(signed.isFailure()).as("url as %s", refused).isTrue();
      assertThat(signed.error().kind()).isIn(ErrorKind.FORBIDDEN, ErrorKind.UNAUTHENTICATED);
    }
  }

  @Test
  @DisplayName(
      "AC-BC05-21 a document of E asked through another employer's id -> EMPLOYER_DOCUMENT_NOT_FOUND; unknown documents for URL, replace and delete -> EMPLOYER_DOCUMENT_NOT_FOUND")
  void documentNotFound() {
    Registered r = h.givenActive("C-3001");
    Registered other = h.givenActive("C-3002");
    DocumentId d = h.givenDocument(r, "cert");
    DocumentId unknown = new DocumentId(UUID.randomUUID());

    assertFailure(url(other, d, other.ownerActor()), Codes.DOCUMENT_NOT_FOUND, ErrorKind.NOT_FOUND);
    assertFailure(url(r, unknown, r.ownerActor()), Codes.DOCUMENT_NOT_FOUND);
    assertFailure(
        h.bus.send(new DeleteCompanyDocumentCommand(r.employerId(), unknown, r.ownerActor())),
        Codes.DOCUMENT_NOT_FOUND);
    assertFailure(
        h.bus.send(
            new ReplaceCompanyDocumentCommand(
                r.employerId(), unknown, "x.pdf", "application/pdf", MB, bytes(4), r.ownerActor())),
        Codes.DOCUMENT_NOT_FOUND);
  }

  @Test
  @DisplayName(
      "AC-BC05-21 AC-BC05-32 upload rules for documents (BC-03 COMPANY_DOCUMENT): text/plain -> _UNSUPPORTED_FILE_TYPE, 6 MB PDF -> _FILE_TOO_LARGE; a RECRUITER upload or delete -> _NOT_OWNER")
  void uploadRulesAndRoles() {
    Registered r = h.givenActive("C-4001");
    DocumentId d = h.givenDocument(r, "cert");
    Actor recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));

    assertFailure(upload(r, "text/plain", MB, r.ownerActor()), Codes.UNSUPPORTED_FILE_TYPE);
    assertFailure(upload(r, "application/pdf", 6 * MB, r.ownerActor()), Codes.FILE_TOO_LARGE);
    assertFailure(
        upload(r, "application/pdf", MB, recruiter), Codes.NOT_OWNER, ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(new DeleteCompanyDocumentCommand(r.employerId(), d, recruiter)),
        Codes.NOT_OWNER);
    assertThat(h.documents.live(CompanyFilePurpose.DOCUMENT)).containsExactly(d);
  }

  private Result<DocumentId> upload(Registered r, String type, long size, Actor actor) {
    return h.bus.send(
        new UploadCompanyDocumentCommand(
            r.employerId(), CompanyDocumentType.OTHER, "doc", type, size, bytes(4), actor));
  }
}
