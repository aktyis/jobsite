package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.T0;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.FakeIdentityProvisioning.Creation;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.application.command.RegisterJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.Gender;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileVisibility;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — registration (Level 1, US-05) with synchronous IAM provisioning, and activation on
 * {@code UserAccountActivated} (#45). The REST shape of AC-01/02/03/05 (400 field errors, 409 with
 * {@code loginUrl}/{@code recoveryUrl}, labelled gender) is asserted in {@code RestEndpointsIT}.
 */
@Tag("BC-04")
class RegistrationAndActivationAcceptanceTest {

  private static final UserAccountId U =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000aa01"));

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  @Test
  @DisplayName(
      "T-BC04-A01 AC-BC04-04 IdentityProvisioning returns U and the email is free: seeker JobSeekerId(U.value) stored PENDING_ACTIVATION, LEVEL_1, PUBLIC, no consent; #1 carries only jobSeekerId, language, registeredAt")
  void registers() {
    jsp.identity.nextAccount(U);

    JobSeekerId id = assertSuccess(jsp.register(EMAIL, MOBILE));

    assertThat(id).isEqualTo(new JobSeekerId(U.value()));
    MyProfileDto profile = jsp.profile(id);
    assertThat(profile.accountStatus()).isEqualTo(AccountStatus.PENDING_ACTIVATION);
    assertThat(profile.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_1);
    assertThat(profile.visibility()).isEqualTo(ProfileVisibility.PUBLIC);
    assertThat(profile.behaviorConsentGiven()).isFalse();
    assertThat(profile.eligibleForMatching()).isFalse();
    assertThat(jsp.events.events())
        .containsExactly(new JobSeekerRegistered(new JobSeekerId(U.value()), Language.AR, T0));
  }

  @Test
  @DisplayName(
      "AC-BC04-04 the IAM account is requested with the seeker's email, mobile, password and language (createUserAccount via the port), and the password array is zeroed after the call (plan rule 8)")
  void provisioningRequest() {
    jsp.identity.nextAccount(U);

    assertSuccess(jsp.register(EMAIL, MOBILE));

    assertThat(jsp.identity.creations()).hasSize(1);
    Creation creation = jsp.identity.creations().get(0);
    assertThat(creation.email()).isEqualTo(EMAIL);
    assertThat(creation.mobile()).isEqualTo(MOBILE);
    assertThat(creation.language()).isEqualTo(Language.AR);
    assertThat(creation.password()).isNotEmpty().containsOnly('\0');
  }

  @Test
  @DisplayName(
      "AC-BC04-05 the stored profile keeps the chosen gender code (FEMALE/MALE only, a closed enum); it is visible to the owner only")
  void genderKept() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);

    assertThat(jsp.profile(id).gender()).isEqualTo(Gender.FEMALE);
    assertThat(Gender.values()).extracting(Enum::name).containsExactlyInAnyOrder("FEMALE", "MALE");
  }

  @Test
  @DisplayName(
      "T-BC04-A02 AC-BC04-02 INV-BC04-08 the email is already used by a seeker: _EMAIL_TAKEN (CONFLICT), IdentityProvisioning not called")
  void emailTaken() {
    jsp.givenRegistered(EMAIL, MOBILE);
    jsp.events.clear();
    int callsBefore = jsp.identity.creations().size();

    Error error =
        assertFailure(jsp.register(EMAIL, "+970599000222"), Codes.EMAIL_TAKEN, ErrorKind.CONFLICT);

    assertThat(error).isNotNull();
    assertThat(jsp.identity.creations()).hasSize(callsBefore);
    assertThat(jsp.events.events()).isEmpty();
    assertThat(jsp.seekers.size()).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC04-02 INV-BC04-08 the mobile is already used by a seeker: _MOBILE_TAKEN (CONFLICT), IdentityProvisioning not called")
  void mobileTaken() {
    jsp.givenRegistered(EMAIL, MOBILE);
    int callsBefore = jsp.identity.creations().size();

    assertFailure(jsp.register("other@example.ps", MOBILE), Codes.MOBILE_TAKEN, ErrorKind.CONFLICT);

    assertThat(jsp.identity.creations()).hasSize(callsBefore);
  }

  @Test
  @DisplayName(
      "T-BC04-A03 AC-BC04-03 IAM rejects the password (port answers _PASSWORD_POLICY): _PASSWORD_POLICY (VALIDATION) returned, nothing saved, no event")
  void passwordPolicy() {
    jsp.identity.failNextCreation(
        Error.validation(Codes.PASSWORD_POLICY, "password does not meet the policy"));

    assertFailure(jsp.register(EMAIL, MOBILE), Codes.PASSWORD_POLICY, ErrorKind.VALIDATION);

    assertThat(jsp.seekers.size()).isZero();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §10 RegisterJobSeeker: IAM unavailable → _IDENTITY_UNAVAILABLE (UNAVAILABLE), nothing saved, no event")
  void identityUnavailable() {
    jsp.identity.failNextCreation(Error.unavailable(Codes.IDENTITY_UNAVAILABLE, "IAM down"));

    assertFailure(jsp.register(EMAIL, MOBILE), Codes.IDENTITY_UNAVAILABLE, ErrorKind.UNAVAILABLE);

    assertThat(jsp.seekers.size()).isZero();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A04 AC-BC04-02 provisioning succeeds but the insert hits uq_job_seeker_email (concurrent registration): deleteUnactivatedAccount(U) is called, _EMAIL_TAKEN returned, no seeker, no #1")
  void compensation() {
    jsp.identity.nextAccount(U);
    jsp.seekers.raceOnNextAdd(Codes.EMAIL_TAKEN);

    assertFailure(jsp.register(EMAIL, MOBILE), Codes.EMAIL_TAKEN);

    assertThat(jsp.identity.deletions()).containsExactly(U);
    assertThat(jsp.seekers.size()).isZero();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-01 a blank first or last name → _INVALID_NAME; IdentityProvisioning not called")
  void blankName() {
    assertFailure(
        jsp.bus.send(
            new RegisterJobSeekerCommand(
                " ",
                "Haddad",
                EMAIL,
                MOBILE,
                "Str0ng!Passw0rd".toCharArray(),
                Gender.FEMALE,
                Language.AR)),
        Codes.INVALID_NAME);
    assertFailure(
        jsp.bus.send(
            new RegisterJobSeekerCommand(
                "Lina",
                "",
                EMAIL,
                MOBILE,
                "Str0ng!Passw0rd".toCharArray(),
                Gender.FEMALE,
                Language.AR)),
        Codes.INVALID_NAME);

    assertThat(jsp.identity.creations()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-01 an invalid email (\"A@B\") → _INVALID_EMAIL; a mobile not in E.164 (0599123456) → _INVALID_MOBILE; IdentityProvisioning not called")
  void invalidContact() {
    assertFailure(jsp.register("A@B", MOBILE), Codes.INVALID_EMAIL, ErrorKind.VALIDATION);
    assertFailure(jsp.register(EMAIL, "0599123456"), Codes.INVALID_MOBILE, ErrorKind.VALIDATION);

    assertThat(jsp.identity.creations()).isEmpty();
    assertThat(jsp.seekers.size()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC04-A05 AC-BC04-06 #45 (SEEKER) for a PENDING_ACTIVATION seeker → ACTIVE; the same envelope delivered again is a successful no-op (still ACTIVE, no event)")
  void activation() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);
    jsp.events.clear();
    EventEnvelope<UserAccountActivated> envelope = jsp.activated(id, AccountType.SEEKER);

    assertSuccess(jsp.bus.deliver(JobSeekerProfileHarness.ACTIVATED_HANDLER, envelope));
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);

    assertSuccess(jsp.bus.deliver(JobSeekerProfileHarness.ACTIVATED_HANDLER, envelope));
    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-06 INV-BC04-09 a PENDING_ACTIVATION seeker cannot complete Level 2 (_NOT_ACTIVATED) even with the Level 2 data entered later")
  void pendingCannotCompleteLevel2() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);

    assertFailure(jsp.complete(id, OnboardingLevel.LEVEL_2), Codes.NOT_ACTIVATED);

    assertThat(jsp.profile(id).onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_1);
  }

  @Test
  @DisplayName(
      "T-BC04-A06 #45 with accountType EMPLOYER (and STAFF) is ignored: Success, the seeker with the same id stays PENDING_ACTIVATION, no event")
  void employerIgnored() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);
    jsp.events.clear();

    assertSuccess(
        jsp.bus.deliver(
            JobSeekerProfileHarness.ACTIVATED_HANDLER, jsp.activated(id, AccountType.EMPLOYER)));
    assertSuccess(
        jsp.bus.deliver(
            JobSeekerProfileHarness.ACTIVATED_HANDLER, jsp.activated(id, AccountType.STAFF)));

    assertThat(jsp.profile(id).accountStatus()).isEqualTo(AccountStatus.PENDING_ACTIVATION);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC04-A06 #45 EMPLOYER for an id no seeker has: Success (not a retry), nothing stored")
  void employerUnknownIgnored() {
    JobSeekerId stranger = new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-0000000e0001"));

    assertSuccess(
        jsp.bus.deliver(
            JobSeekerProfileHarness.ACTIVATED_HANDLER,
            jsp.activated(stranger, AccountType.EMPLOYER)));

    assertThat(jsp.seekers.size()).isZero();
  }

  @Test
  @DisplayName(
      "Q-BC04-PL-05 #45 SEEKER for an unknown seeker → Failure _NOT_FOUND with kind UNAVAILABLE (the inbox retries, never REJECTED)")
  void unknownSeekerRetried() {
    JobSeekerId stranger = new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-0000000e0002"));

    Result<Void> result =
        jsp.bus.deliver(
            JobSeekerProfileHarness.ACTIVATED_HANDLER, jsp.activated(stranger, AccountType.SEEKER));

    assertFailure(result, Codes.NOT_FOUND, ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName("package §10 GetMyProfile for an unknown seeker → _NOT_FOUND (NOT_FOUND)")
  void unknownProfile() {
    assertFailure(
        jsp.bus.ask(
            new GetMyProfileQuery(
                new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-0000000e0003")))),
        Codes.NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }
}
