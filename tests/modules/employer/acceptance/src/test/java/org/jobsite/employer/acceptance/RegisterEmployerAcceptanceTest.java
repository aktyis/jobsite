package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.EmployerHarness.T0;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.FakeIdentityProvisioning;
import org.jobsite.employer.application.command.RegisterEmployerCommand;
import org.jobsite.employer.contracts.events.EmployerRegistered;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.domain.model.RegistrationStep;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Slice S1 — RegisterEmployer (Step 1) with IAM owner provisioning (package §10, §14.2). */
@Tag("BC-05")
class RegisterEmployerAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  private static RegisterEmployerCommand with(
      RegisterEmployerCommand c,
      String email,
      String mobile,
      String companyId,
      String registrationNumber,
      String vatNumber) {
    return new RegisterEmployerCommand(
        c.companyName(),
        email,
        mobile,
        companyId,
        registrationNumber,
        vatNumber,
        c.password(),
        c.preferredLanguage());
  }

  @Test
  @DisplayName(
      "T-BC05-A01 AC-BC05-05 AC-BC05-04 AC-BC05-01 register: employer PENDING_ACTIVATION/STEP_1_DONE/UNVERIFIED, the provisioned user is the only OWNER, #19 carries employerId + registeredAt only, the owner account is provisioned with the given contact, password and language")
  void registersEmployer() {
    RegisterEmployerCommand command = h.registration("C-1001");

    EmployerId id = assertSuccess(h.register(command));

    FakeIdentityProvisioning.Created owner = h.iam.lastCreated();
    assertThat(h.iam.created()).hasSize(1);
    assertThat(owner.email()).isEqualTo(command.email());
    assertThat(owner.mobile()).isEqualTo(command.mobile());
    assertThat(owner.password()).isEqualTo(EmployerHarness.PASSWORD);
    assertThat(owner.language()).isEqualTo(Language.EN);

    Employer e = h.employer(id);
    assertThat(e.status()).isEqualTo(EmployerStatus.PENDING_ACTIVATION);
    assertThat(e.registrationStep()).isEqualTo(RegistrationStep.STEP_1_DONE);
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(e.members()).hasSize(1);
    assertThat(e.members().get(0).userAccountId()).isEqualTo(owner.id());
    assertThat(e.members().get(0).role()).isEqualTo(MembershipRole.OWNER);
    assertThat(e.registeredAt()).isEqualTo(T0);
    assertThat(h.eventsFor(id)).containsExactly(new EmployerRegistered(id, T0));
  }

  @Test
  @DisplayName(
      "AC-BC05-01 the registration number is optional: Step 1 without registration number and VAT succeeds")
  void registrationNumberOptional() {
    RegisterEmployerCommand c = h.registration("C-1002");

    assertSuccess(h.register(with(c, c.email(), c.mobile(), c.companyId(), null, null)));
  }

  @Test
  @DisplayName(
      "T-BC05-A02 AC-BC05-03 a taken company ID -> EMPLOYER_COMPANY_ID_TAKEN (CONFLICT); provisioning is not called, no second #19")
  void companyIdTaken() {
    h.givenRegistered("C-2001");
    RegisterEmployerCommand second = h.registration("C-2001");
    second = with(second, second.email(), second.mobile(), "C-2001", "REG-OTHER", null);

    Result<EmployerId> r = h.register(second);

    assertFailure(r, Codes.COMPANY_ID_TAKEN, ErrorKind.CONFLICT);
    assertThat(h.iam.calls("create")).hasSize(1);
    assertThat(h.events.eventsOfType(EmployerRegistered.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC05-03 BC05-Q07 the company ID is trimmed and upper-cased before the uniqueness check")
  void companyIdNormalised() {
    h.givenRegistered("C-2101");
    RegisterEmployerCommand second = h.registration("x");
    second = with(second, second.email(), second.mobile(), "  c-2101 ", "REG-OTHER-2", null);

    assertFailure(h.register(second), Codes.COMPANY_ID_TAKEN);
    assertThat(h.iam.calls("create")).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC05-03 a taken registration number -> EMPLOYER_REGISTRATION_NUMBER_TAKEN (CONFLICT); provisioning is not called")
  void registrationNumberTaken() {
    h.givenRegistered("C-2201");
    RegisterEmployerCommand second = h.registration("C-2202");
    second = with(second, second.email(), second.mobile(), "C-2202", "REG-C-2201", null);

    assertFailure(h.register(second), Codes.REGISTRATION_NUMBER_TAKEN, ErrorKind.CONFLICT);
    assertThat(h.iam.calls("create")).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A03 AC-BC05-05 the save fails after provisioning (unique race) -> the failure is returned and deleteUnactivatedAccount(U) compensates; no #19")
  void saveFailureCompensates() {
    h.employers.failNextAdd(
        Error.conflict(Codes.COMPANY_ID_TAKEN, "race on uq_employer_company_id"));

    Result<EmployerId> r = h.register(h.registration("C-3001"));

    assertFailure(r, Codes.COMPANY_ID_TAKEN);
    assertThat(h.iam.calls("delete"))
        .containsExactly(FakeIdentityProvisioning.delete(h.iam.lastCreated().id()));
    assertThat(h.events.eventsOfType(EmployerRegistered.class)).isEmpty();
    assertThat(h.employers.count()).isZero();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "not-an-email", "a@"})
  @DisplayName(
      "AC-BC05-01 an invalid or missing email -> EMPLOYER_INVALID_EMAIL; nothing provisioned")
  void invalidEmail(String email) {
    RegisterEmployerCommand c = h.registration("C-4001");

    assertFailure(
        h.register(with(c, email, c.mobile(), c.companyId(), null, null)),
        Codes.INVALID_EMAIL,
        ErrorKind.VALIDATION);
    assertThat(h.iam.calls()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "0599123456", "+97"})
  @DisplayName(
      "AC-BC05-01 an invalid or missing mobile -> EMPLOYER_INVALID_MOBILE; nothing provisioned")
  void invalidMobile(String mobile) {
    RegisterEmployerCommand c = h.registration("C-4002");

    assertFailure(
        h.register(with(c, c.email(), mobile, c.companyId(), null, null)),
        Codes.INVALID_MOBILE,
        ErrorKind.VALIDATION);
    assertThat(h.iam.calls()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "a", "ab", "has space", "C_1", "123456789012345678901234567890123"})
  @DisplayName(
      "AC-BC05-01 BC05-Q07 an invalid or missing company ID -> EMPLOYER_INVALID_COMPANY_ID; nothing provisioned")
  void invalidCompanyId(String companyId) {
    RegisterEmployerCommand c = h.registration("C-4003");

    assertFailure(
        h.register(with(c, c.email(), c.mobile(), companyId, null, null)),
        Codes.INVALID_COMPANY_ID,
        ErrorKind.VALIDATION);
    assertThat(h.iam.calls()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-01 a malformed registration number / VAT number -> EMPLOYER_INVALID_REGISTRATION_NUMBER / EMPLOYER_INVALID_VAT_NUMBER")
  void invalidRegistrationAndVat() {
    RegisterEmployerCommand c = h.registration("C-4004");

    assertFailure(
        h.register(with(c, c.email(), c.mobile(), c.companyId(), "r!", null)),
        Codes.INVALID_REGISTRATION_NUMBER);
    assertFailure(
        h.register(with(c, c.email(), c.mobile(), c.companyId(), null, "v!")),
        Codes.INVALID_VAT_NUMBER);
    assertThat(h.iam.calls()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-05 package §9.2 IAM failures pass through with their EMPLOYER_ code (email/mobile taken, password policy, identity unavailable); nothing saved")
  void identityFailuresPassThrough() {
    List<Error> failures =
        List.of(
            Error.conflict(Codes.EMAIL_TAKEN, "email"),
            Error.conflict(Codes.MOBILE_TAKEN, "mobile"),
            Error.validation(Codes.PASSWORD_POLICY, "policy"),
            Error.unavailable(Codes.IDENTITY_UNAVAILABLE, "down"));
    int n = 0;
    for (Error failure : failures) {
      h.iam.failNextCreate(failure);
      n++;

      assertFailure(h.register(h.registration("C-50" + n + "0")), failure.code());
    }
    assertThat(h.employers.count()).isZero();
    assertThat(h.events.events()).isEmpty();
  }
}
