package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.SOURCE_IP;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.USER_AGENT;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.VALID_TOTP;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.MessageContextHolder;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.InMemoryBus;
import org.jobsite.identityaccess.acceptance.support.FakeMessageContextHolder;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.SessionOverridingIdentityProvider;
import org.jobsite.identityaccess.application.IdentityAccessApplicationModule;
import org.jobsite.identityaccess.application.IdentityAccessDependencies;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CreateStaffAccountCommand;
import org.jobsite.identityaccess.application.command.ExtendSessionCommand;
import org.jobsite.identityaccess.application.command.LogInCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.LogOutCommand;
import org.jobsite.identityaccess.application.command.RefineRequestCommand;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * P3-PH5-C (T-BC01-C01 to C10): when the identity provider decides the session id of the token it
 * issues (Keycloak: the {@code sid} claim), BC-01 stores the {@code UserSession} under that id,
 * never under the id it generated, on every path that starts a session (password login, MFA
 * verification, first-login MFA enrollment). Without an override the behaviour is unchanged.
 *
 * <p>The module is assembled like {@link IdentityHarness} does, with the same repositories and
 * clock, but with the IdP port replaced by a wrapper of the fake that can answer a session id.
 */
@Tag("BC-01")
class ProviderSessionIdAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final String STAFF_EMAIL = "editor@jobsite.ps";
  private static final String STAFF_MOBILE = "+970599100100";

  /** Far from the {@code SequentialIdGenerator} range, so it can never equal a generated id. */
  private static final SessionId KC_SID =
      new SessionId(UUID.fromString("5eed0000-0000-4000-8000-00000000c001"));

  private static final SessionId KC_SID_2 =
      new SessionId(UUID.fromString("5eed0000-0000-4000-8000-00000000c002"));

  private IdentityHarness iam;
  private SessionOverridingIdentityProvider provider;
  private InMemoryBus bus;

  @BeforeEach
  void assemble() {
    iam = new IdentityHarness();
    provider = new SessionOverridingIdentityProvider(iam.idp);
    FakeMessageContextHolder context = new FakeMessageContextHolder();
    MessageContextHolder holder = context;
    IdentityAccessDependencies deps =
        new IdentityAccessDependencies(
            iam.accounts,
            iam.otpChallenges,
            iam.sessions,
            iam.mfaTickets,
            iam.accessLog,
            iam.settings,
            provider,
            iam.sender,
            iam.otpCodes,
            iam.hasher,
            iam.clock,
            iam.ids,
            iam.events,
            holder,
            IdentityHarness.PUBLIC_BASE_URL);
    bus = InMemoryBus.of(IdentityAccessApplicationModule.handlers(deps));
    context.delegateTo(bus);
  }

  private Result<LogInOutcome> logIn(String loginName) {
    return bus.send(new LogInCommand(loginName, PASSWORD.toCharArray(), SOURCE_IP, USER_AGENT));
  }

  private Result<SessionView> currentSession(SessionId sid) {
    return bus.ask(new GetCurrentSession(sid));
  }

  private Result<Actor> refine(UserAccountId id, Set<Role> roles, boolean mfaClaim, SessionId sid) {
    return bus.send(
        new RefineRequestCommand(Actor.user(id, roles, mfaClaim), sid.value().toString()));
  }

  private IssuedTokens loginTokens(String loginName) {
    LogInOutcome outcome = assertSuccess(logIn(loginName));
    assertThat(outcome).isInstanceOf(LogInOutcome.Authenticated.class);
    return ((LogInOutcome.Authenticated) outcome).tokens();
  }

  private List<UserSession> openSessions(UserAccountId id) {
    return iam.sessions.findOpenOf(id);
  }

  @Test
  @DisplayName(
      "T-BC01-C01 a provider that returns a session id: LogIn stores the UserSession under that id, not under the generated one")
  void sessionStoredUnderProviderId() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);

    IssuedTokens tokens = loginTokens(EMAIL);

    SessionId generated = iam.idp.lastIssued().sessionId();
    assertThat(generated).isNotEqualTo(KC_SID);
    assertThat(iam.sessions.findById(KC_SID)).isPresent();
    assertThat(iam.sessions.findById(KC_SID).orElseThrow().userAccountId()).isEqualTo(id);
    assertThat(iam.sessions.findById(generated)).isEmpty();
    assertThat(openSessions(id)).extracting(UserSession::id).containsExactly(KC_SID);
    assertThat(tokens.accessToken()).isEqualTo("access-" + KC_SID);
    SessionView view = assertSuccess(currentSession(KC_SID));
    assertThat(view.userAccountId()).isEqualTo(id);
    assertThat(view.roles()).containsExactly(Role.JOB_SEEKER);
    assertFailure(currentSession(generated), "IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "T-BC01-C02 a token whose sid is the provider's session id passes RefineRequest with the account's roles; the generated id is IDENTITY_ACCESS_SESSION_EXPIRED")
  void refineWithProviderSid() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);
    loginTokens(EMAIL);
    SessionId generated = iam.idp.lastIssued().sessionId();

    Actor refined = assertSuccess(refine(id, Set.of(Role.JOB_SEEKER), false, KC_SID));

    assertThat(refined.userAccountId()).isEqualTo(id);
    assertThat(refined.roles()).containsExactly(Role.JOB_SEEKER);
    assertFailure(
        refine(id, Set.of(Role.JOB_SEEKER), false, generated), "IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "T-BC01-C03 a provider that returns no session id (Local adapter): the session is stored under the generated id, the token carries it, nothing else is stored")
  void noOverrideKeepsGeneratedId() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);

    IssuedTokens tokens = loginTokens(EMAIL);

    SessionId generated = iam.idp.lastIssued().sessionId();
    assertThat(tokens.accessToken()).isEqualTo("access-" + generated);
    assertThat(openSessions(id)).extracting(UserSession::id).containsExactly(generated);
    assertThat(assertSuccess(currentSession(generated)).userAccountId()).isEqualTo(id);
    assertSuccess(refine(id, Set.of(Role.JOB_SEEKER), false, generated));
    assertThat(iam.sessions.findById(KC_SID)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-C04 LogOut with the provider's session id ends that session: later use is IDENTITY_ACCESS_SESSION_EXPIRED, LOGOUT is logged, RefineRequest refuses it")
  void logOutThroughProviderId() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);
    loginTokens(EMAIL);
    assertSuccess(currentSession(KC_SID));

    assertSuccess(bus.send(new LogOutCommand(KC_SID)));

    assertFailure(currentSession(KC_SID), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertFailure(bus.send(new ExtendSessionCommand(KC_SID)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertFailure(
        refine(id, Set.of(Role.JOB_SEEKER), false, KC_SID), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(openSessions(id)).isEmpty();
    assertThat(iam.accessEventTypesOf(id)).contains("LOGOUT");
  }

  @Test
  @DisplayName(
      "T-BC01-C05 ExtendSession with the provider's session id moves idleExpiresAt to now + idle timeout (30 min)")
  void extendThroughProviderId() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);
    loginTokens(EMAIL);
    iam.clock.advance(java.time.Duration.ofMinutes(10));

    SessionView extended = assertSuccess(bus.send(new ExtendSessionCommand(KC_SID)));

    assertThat(extended.idleExpiresAt())
        .isEqualTo(IdentityHarness.T0.plus(java.time.Duration.ofMinutes(40)));
    assertThat(assertSuccess(currentSession(KC_SID)).idleExpiresAt())
        .isEqualTo(IdentityHarness.T0.plus(java.time.Duration.ofMinutes(40)));
  }

  @Test
  @DisplayName(
      "T-BC01-C06 two logins of one user with two provider session ids give two live sessions; ending one leaves the other")
  void independentSessions() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);
    loginTokens(EMAIL);
    provider.overrideNext(KC_SID_2);
    loginTokens(MOBILE);

    assertThat(openSessions(id))
        .extracting(UserSession::id)
        .containsExactlyInAnyOrder(KC_SID, KC_SID_2);

    assertSuccess(bus.send(new LogOutCommand(KC_SID)));

    assertFailure(currentSession(KC_SID), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertSuccess(currentSession(KC_SID_2));
  }

  @Test
  @DisplayName(
      "T-BC01-C07 a failed login (wrong password) issues no token and stores no session, even with an override queued")
  void failedLoginStoresNothing() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    provider.overrideNext(KC_SID);

    assertFailure(
        bus.send(new LogInCommand(EMAIL, "Wrong0ne".toCharArray(), SOURCE_IP, USER_AGENT)),
        "IDENTITY_ACCESS_INVALID_CREDENTIALS");

    assertThat(iam.sessions.findById(KC_SID)).isEmpty();
    assertThat(openSessions(id)).isEmpty();
  }

  private void givenStaff(Set<Role> roles) {
    assertSuccess(
        iam.bus.send(
            new CreateStaffAccountCommand(STAFF_EMAIL, STAFF_MOBILE, roles, Language.EN, ADMIN)));
    iam.givenPasswordSetWithSmsCode(STAFF_EMAIL, STAFF_MOBILE, PASSWORD);
  }

  private String enrollmentToken() {
    LogInOutcome outcome = assertSuccess(logIn(STAFF_EMAIL));
    assertThat(outcome).isInstanceOf(LogInOutcome.MfaEnrollmentRequired.class);
    return ((LogInOutcome.MfaEnrollmentRequired) outcome).mfaEnrollmentToken();
  }

  @Test
  @DisplayName(
      "T-BC01-C08 first-login MFA enrollment (staff): CompleteFirstLoginMfaEnrollment stores the MFA-verified session under the provider's session id, not the generated one")
  void firstLoginEnrollmentUsesProviderId() {
    givenStaff(Set.of(Role.ADMIN));
    String token = enrollmentToken();
    provider.overrideNext(KC_SID);

    IssuedTokens tokens =
        assertSuccess(bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, VALID_TOTP)));

    SessionId generated = iam.idp.lastIssued().sessionId();
    assertThat(generated).isNotEqualTo(KC_SID);
    assertThat(tokens.accessToken()).isEqualTo("access-" + KC_SID);
    assertThat(iam.sessions.findById(generated)).isEmpty();
    UserSession stored = iam.sessions.findById(KC_SID).orElseThrow();
    assertThat(stored.mfaVerified()).isTrue();
    assertThat(assertSuccess(currentSession(KC_SID)).roles()).containsExactly(Role.ADMIN);
    UserAccountId staff = stored.userAccountId();
    assertThat(assertSuccess(refine(staff, Set.of(Role.ADMIN), true, KC_SID)).mfaVerified())
        .isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-C09 MFA login (staff with a factor): VerifyMfaCode stores the MFA-verified session under the provider's session id, not the generated one")
  void verifyMfaUsesProviderId() {
    givenStaff(Set.of(Role.ADMIN));
    assertSuccess(
        bus.send(new CompleteFirstLoginMfaEnrollmentCommand(enrollmentToken(), VALID_TOTP)));
    LogInOutcome outcome = assertSuccess(logIn(STAFF_EMAIL));
    assertThat(outcome).isInstanceOf(LogInOutcome.MfaRequired.class);
    String challenge = ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken();
    provider.overrideNext(KC_SID_2);

    IssuedTokens tokens = assertSuccess(bus.send(new VerifyMfaCodeCommand(challenge, VALID_TOTP)));

    SessionId generated = iam.idp.lastIssued().sessionId();
    assertThat(generated).isNotEqualTo(KC_SID_2);
    assertThat(tokens.accessToken()).isEqualTo("access-" + KC_SID_2);
    assertThat(iam.sessions.findById(generated)).isEmpty();
    UserSession stored = iam.sessions.findById(KC_SID_2).orElseThrow();
    assertThat(stored.mfaVerified()).isTrue();
    assertThat(
            assertSuccess(refine(stored.userAccountId(), Set.of(Role.ADMIN), true, KC_SID_2))
                .mfaVerified())
        .isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-C10 the MFA paths without an override keep the generated id (staff enrollment and MFA login)")
  void mfaPathsWithoutOverrideUnchanged() {
    givenStaff(Set.of(Role.ADMIN));
    IssuedTokens enrolled =
        assertSuccess(
            bus.send(new CompleteFirstLoginMfaEnrollmentCommand(enrollmentToken(), VALID_TOTP)));
    SessionId first = iam.idp.lastIssued().sessionId();
    assertThat(enrolled.accessToken()).isEqualTo("access-" + first);
    assertThat(iam.sessions.findById(first)).isPresent();

    LogInOutcome outcome = assertSuccess(logIn(STAFF_EMAIL));
    String challenge = ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken();
    IssuedTokens verified =
        assertSuccess(bus.send(new VerifyMfaCodeCommand(challenge, VALID_TOTP)));

    SessionId second = iam.idp.lastIssued().sessionId();
    assertThat(second).isNotEqualTo(first);
    assertThat(verified.accessToken()).isEqualTo("access-" + second);
    assertThat(iam.sessions.findById(second).orElseThrow().mfaVerified()).isTrue();
  }
}
