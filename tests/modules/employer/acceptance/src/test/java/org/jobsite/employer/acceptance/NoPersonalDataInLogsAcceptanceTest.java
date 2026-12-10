package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.bytes;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.acceptance.support.LogCapture;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.IssueCompanyDocumentUrlCommand;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.application.command.UploadCompanyDocumentCommand;
import org.jobsite.employer.domain.model.CompanyDocumentType;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * NFR-39, Q-BC05-P07 ("WARN with userAccountId only"), Q-BC05-P12 ("ERROR with IDs"): the failure
 * and refusal paths that are most likely to log do not write the email, mobile, password or a
 * document's display/file name into any log line or logged exception (test audit S-4).
 */
@Tag("BC-05")
class NoPersonalDataInLogsAcceptanceTest {

  private static final String DISPLAY_NAME = "Secret tax file of Mr Haddad";
  private static final String FILE_NAME = "haddad-private.pdf";

  private final EmployerHarness h = new EmployerHarness();

  private static void assertNoneContains(LogCapture logs, List<String> secrets) {
    for (String line : logs.texts()) {
      for (String secret : secrets) {
        assertThat(line).as("log line leaks personal data").doesNotContain(secret);
      }
    }
  }

  @Test
  @DisplayName(
      "NFR-39 registration failures (IAM refusal, IAM down, save race with compensation) log no email, mobile or password")
  void registrationFailures() {
    List<String> secrets = new ArrayList<>();
    try (LogCapture logs = new LogCapture()) {
      RegisterEmployerCommand a = h.registration("C-P001");
      h.iam.failNextCreate(Error.conflict("EMPLOYER_EMAIL_TAKEN", "taken"));
      h.register(a);

      RegisterEmployerCommand b = h.registration("C-P002");
      h.iam.failNextCreate(Error.unavailable(Codes.IDENTITY_UNAVAILABLE, "down"));
      h.register(b);

      RegisterEmployerCommand c = h.registration("C-P003");
      h.employers.failNextAdd(Error.conflict(Codes.COMPANY_ID_TAKEN, "race"));
      h.register(c);

      for (RegisterEmployerCommand cmd : List.of(a, b, c)) {
        secrets.add(cmd.email());
        secrets.add(cmd.mobile());
      }
      secrets.add(EmployerHarness.PASSWORD);
      assertNoneContains(logs, secrets);
    }
  }

  @Test
  @DisplayName(
      "Q-BC05-P07 #45 for an unknown owner (UNAVAILABLE, logged) and member add with an IAM failure log no contact data of the employer")
  void activationAndMembershipFailures() {
    RegisterEmployerCommand cmd = h.registration("C-P004");
    Registered r = h.givenRegistered(cmd);
    try (LogCapture logs = new LogCapture()) {
      h.deliverActivation(h.userAccountActivated(h.newUser(), AccountType.EMPLOYER));
      h.givenActivated(r);
      h.iam.failGrants(Error.unavailable(Codes.IDENTITY_UNAVAILABLE, "down"));
      h.bus.send(
          new AddMemberCommand(
              r.employerId(), h.newUser(), MembershipRole.RECRUITER, r.ownerActor()));

      assertNoneContains(logs, List.of(cmd.email(), cmd.mobile(), EmployerHarness.PASSWORD));
    }
  }

  @Test
  @DisplayName(
      "AC-BC05-22 NFR-39 refused document access (RECRUITER, JOB_SEEKER, GUEST, other OWNER) and a failed store log no document display or file name")
  void documentRefusals() {
    Registered r = h.givenActive("C-P005");
    Registered other = h.givenActive("C-P006");
    var doc =
        h.bus.send(
            new UploadCompanyDocumentCommand(
                r.employerId(),
                CompanyDocumentType.VAT_CERTIFICATE,
                DISPLAY_NAME,
                "application/pdf",
                64,
                bytes(64),
                r.ownerActor()));
    var recruiter = TestActors.employerRecruiter(h.givenMember(r, MembershipRole.RECRUITER));
    try (LogCapture logs = new LogCapture()) {
      for (var actor :
          List.of(
              recruiter,
              TestActors.jobSeeker(h.newUser()),
              TestActors.guest(),
              other.ownerActor())) {
        h.bus.send(new IssueCompanyDocumentUrlCommand(r.employerId(), doc.value(), actor));
      }
      h.documents.failNextStore(Error.unavailable(Codes.DOCUMENT_STORE_UNAVAILABLE, "down"));
      h.bus.send(
          new UploadCompanyDocumentCommand(
              r.employerId(),
              CompanyDocumentType.VAT_CERTIFICATE,
              FILE_NAME,
              "application/pdf",
              64,
              bytes(64),
              r.ownerActor()));

      assertNoneContains(logs, List.of(DISPLAY_NAME, FILE_NAME));
    }
  }
}
