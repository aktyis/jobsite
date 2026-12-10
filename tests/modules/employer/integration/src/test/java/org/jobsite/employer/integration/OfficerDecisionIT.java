package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.contracts.api.VerificationCaseView;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S8 — officer decisions and the case reader on PostgreSQL. */
class OfficerDecisionIT extends EmployerIntegrationTest {

  private static final UserAccountId OFFICER = new UserAccountId(UUID.randomUUID());

  private long decisions(Registered r, String decision) {
    return count(
        "SELECT count(*) FROM employer.verification_decision d"
            + " JOIN employer.verification_request v ON v.id = d.verification_request_id"
            + " WHERE v.employer_id = ? AND d.decision = ?",
        r.employerId().value(),
        decision);
  }

  @Test
  @DisplayName(
      "T-BC05-I09 AC-BC05-26 RejectVerification commits state REJECTED, the decision and the #49 outbox row (aggregateType VerificationRequest) together; a forced rollback leaves none of them")
  void rejectInOneTransaction() throws Exception {
    Registered r = registerManualReview(newCompanyId());
    Runnable drop = failOutboxInsert("EmployerVerificationRejected", r.employerId());
    try {
      Throwable thrown =
          catchThrowable(() -> officer.reject(r.employerId(), OFFICER, "docs invalid"));
      assertThat(thrown == null || thrown instanceof RuntimeException).isTrue();

      assertThat(requestState(r.employerId())).isEqualTo("MANUAL_REVIEW");
      assertThat(decisions(r, "REJECTED")).isZero();
      assertThat(outboxCount("EmployerVerificationRejected", r.employerId())).isZero();
    } finally {
      drop.run();
    }

    assertSuccess(officer.reject(r.employerId(), OFFICER, "docs invalid"));

    assertThat(requestState(r.employerId())).isEqualTo("REJECTED");
    assertThat(decisions(r, "REJECTED")).isOne();
    assertThat(outboxCount("EmployerVerificationRejected", r.employerId())).isOne();
    assertThat(
            outboxPayload("EmployerVerificationRejected", r.employerId()).path("reason").asText())
        .isEqualTo("docs invalid");
    assertThat(
            jdbc.sql(
                    "SELECT aggregate_type FROM employer.outbox WHERE event_type = 'EmployerVerificationRejected'"
                        + " AND aggregate_id = :a")
                .param("a", r.employerId().value().toString())
                .query(String.class)
                .single())
        .isEqualTo("VerificationRequest");
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("UNVERIFIED");
  }

  @Test
  @DisplayName(
      "T-SAGA-EmployerVerification-06 AC-BC05-14 AC-BC05-35 approve through the facade: request VERIFIED + decision committed, then the employer VERIFIED MANUAL with one #21a outbox row")
  void approveCommitsBothUnits() {
    Registered r = registerManualReview(newCompanyId());

    assertSuccess(officer.approve(r.employerId(), OFFICER));

    assertThat(requestState(r.employerId())).isEqualTo("VERIFIED");
    assertThat(decisions(r, "APPROVED")).isOne();
    assertThat(employerColumn(r.employerId(), "verification_status")).isEqualTo("VERIFIED");
    assertThat(employerColumn(r.employerId(), "verification_method")).isEqualTo("MANUAL");
    assertThat(employerColumn(r.employerId(), "last_applied_verification_request_id"))
        .isEqualTo(latestRequestId(r.employerId()));
    assertThat(outboxCount("EmployerVerified", r.employerId())).isOne();
  }

  @Test
  @DisplayName(
      "T-BC05-A21 AC-BC05-12 AC-BC05-23 findOpenCase from the database (details, auto-check map, documents, decisions, openedAt); documentUrl asks BC-03 for a 5 min signed URL")
  void openCaseFromDatabase() {
    Registered r = registerManualReview(newCompanyId());
    DocumentId doc =
        assertSuccess(
            commands.send(
                new UploadCompanyDocumentCommand(
                    r.employerId(),
                    CompanyDocumentType.REGISTRATION_CERTIFICATE,
                    "Certificate",
                    "application/pdf",
                    1024,
                    new ByteArrayInputStream(new byte[8]),
                    r.ownerActor())));
    assertSuccess(officer.markContacted(r.employerId(), OFFICER, "phoned"));

    VerificationCaseView c = verificationReader.findOpenCase(r.employerId()).orElseThrow();

    assertThat(c.verificationRequestId()).isEqualTo(latestRequestId(r.employerId()));
    assertThat(c.state()).isEqualTo("CONTACTED");
    assertThat(c.companyId()).isEqualTo(r.companyId());
    assertThat(c.registrationNumber()).isEqualTo("R" + r.companyId());
    assertThat(c.autoCheckResult())
        .containsEntry("registrationNumber", "UNAVAILABLE")
        .containsEntry("vatNumber", "UNAVAILABLE")
        .containsEntry("mobile", "UNAVAILABLE");
    assertThat(c.documents()).extracting(d -> d.documentId()).containsExactly(doc);
    assertThat(c.decisions())
        .singleElement()
        .satisfies(d -> {
          assertThat(d.decision()).isEqualTo("CONTACTED");
          assertThat(d.reason()).isEqualTo("phoned");
          assertThat(d.officerId()).isEqualTo(OFFICER);
        });
    assertThat(c.openedAt()).isNotNull();

    Result<URI> url = verificationReader.documentUrl(r.employerId(), doc, OFFICER);
    assertThat(assertSuccess(url).toString()).contains(doc.value().toString());
    assertThat(dls.signedTtls()).last().isEqualTo(Duration.ofMinutes(5));
    assertFailure(
        verificationReader.documentUrl(r.employerId(), new DocumentId(UUID.randomUUID()), OFFICER),
        "EMPLOYER_DOCUMENT_NOT_FOUND");
  }
}
