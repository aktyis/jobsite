package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN_ACCOUNT;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.application.command.LogOutCommand;
import org.jobsite.identityaccess.application.command.RefineRequestCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T1 ({@code build/reviews/BC-01.mutation.md}): the per-request refinement that
 * every OIDC request passes through (package §5.1 {@code IdentitySessionFilter}, §5.2 "session
 * record is authoritative", INV-BC01-10, INV-BC01-11, INV-BC01-16; §12 401 {@code
 * COMMON_UNAUTHENTICATED}). Driven through {@link RefineRequestCommand} on the bus.
 */
@Tag("BC-01")
class RefineRequestMutationTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final String OTHER_EMAIL = "omar@example.ps";
  private static final String OTHER_MOBILE = "+970599000222";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<Actor> refine(Actor actor, String sessionRef) {
    return iam.bus.send(new RefineRequestCommand(actor, sessionRef));
  }

  private static Actor seekerToken(UserAccountId id, boolean mfaClaim) {
    return Actor.user(id, Set.of(Role.JOB_SEEKER), mfaClaim);
  }

  private static String ref(SessionId sid) {
    return sid.value().toString();
  }

  @Test
  @DisplayName(
      "T1a INV-BC01-16 INV-BC01-11 a still-valid token of a DISABLED account is unauthenticated (COMMON_UNAUTHENTICATED)")
  void disabledAccountUnauthenticated() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    assertSuccess(refine(seekerToken(id, false), ref(sid)));

    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));

    assertFailure(refine(seekerToken(id, false), ref(sid)), "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName(
      "T1a INV-BC01-16 INV-BC01-17 a still-valid token of a PURGE_PENDING account (#8) is unauthenticated (COMMON_UNAUTHENTICATED)")
  void purgePendingAccountUnauthenticated() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    assertSuccess(iam.deliver(iam.deletionRequested(id)));

    assertFailure(refine(seekerToken(id, false), ref(sid)), "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName("T1a a token whose sub names no account is unauthenticated (COMMON_UNAUTHENTICATED)")
  void unknownAccountUnauthenticated() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    assertFailure(
        refine(seekerToken(IdentityHarness.unknownAccount(), false), ref(sid)),
        "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName(
      "T1b §5.1 a token without a session reference (null or blank sid) is unauthenticated; an unparsable sid is SESSION_EXPIRED")
  void missingOrMalformedSid() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.givenSession(EMAIL, PASSWORD);

    assertFailure(refine(seekerToken(id, false), null), "COMMON_UNAUTHENTICATED");
    assertFailure(refine(seekerToken(id, false), "   "), "COMMON_UNAUTHENTICATED");
    assertFailure(refine(seekerToken(id, false), "not-a-uuid"), "IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "T1c INV-BC01-10 user A's token carrying user B's live session id is SESSION_EXPIRED")
  void foreignSessionRejected() {
    UserAccountId a = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.givenActiveSeeker(OTHER_EMAIL, OTHER_MOBILE);
    SessionId sessionOfB = iam.givenSession(OTHER_EMAIL, PASSWORD);

    assertFailure(
        refine(seekerToken(a, false), ref(sessionOfB)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    // B's session itself is untouched
    assertSuccess(iam.bus.ask(new GetCurrentSession(sessionOfB)));
  }

  @Test
  @DisplayName("T1d INV-BC01-10 after LogOut the same sid is SESSION_EXPIRED")
  void endedSessionRejected() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    assertSuccess(iam.bus.send(new LogOutCommand(sid)));

    assertFailure(refine(seekerToken(id, false), ref(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "T1d INV-BC01-10 an idle-expired session is SESSION_EXPIRED on refinement and SESSION_EXPIRED is logged")
  void idleSessionRejected() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    iam.clock.advance(Duration.ofMinutes(30).plusSeconds(1));

    assertFailure(refine(seekerToken(id, false), ref(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.accessEventTypesOf(id)).contains("SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "T1e §5.2 INV-BC01-09 a session started without MFA stays non-MFA even when the token claims amr; the claim alone never grants MFA")
  void mfaClaimWithoutVerifiedSession() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    Actor withClaim = assertSuccess(refine(seekerToken(id, true), ref(sid)));
    Actor withoutClaim = assertSuccess(refine(seekerToken(id, false), ref(sid)));

    assertThat(withClaim.mfaVerified()).isFalse();
    assertThat(withoutClaim.mfaVerified()).isFalse();
  }

  @Test
  @DisplayName(
      "T1e §5.2 an MFA-verified session with an MFA token is mfaVerified; the same session with a token without amr is not")
  void mfaVerifiedSessionNeedsTokenToo() {
    IdentityHarness.Staff staff =
        iam.givenStaffWithSession("editor@jobsite.ps", "+970599100100", Set.of(Role.ADMIN));

    Actor mfa =
        assertSuccess(
            refine(Actor.user(staff.id(), Set.of(Role.ADMIN), true), ref(staff.sessionId())));
    Actor noAmr =
        assertSuccess(
            refine(Actor.user(staff.id(), Set.of(Role.ADMIN), false), ref(staff.sessionId())));

    assertThat(mfa.mfaVerified()).isTrue();
    assertThat(mfa.userAccountId()).isEqualTo(staff.id());
    assertThat(noAmr.mfaVerified()).isFalse();
  }

  @Test
  @DisplayName(
      "T1f INV-BC01-11 the refined actor carries the account's current roles, not the token's roles")
  void rolesComeFromTheAccount() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    Actor refined = assertSuccess(refine(Actor.user(id, Set.of(Role.ADMIN), false), ref(sid)));

    assertThat(refined.userAccountId()).isEqualTo(id);
    assertThat(refined.roles()).containsExactly(Role.JOB_SEEKER);
  }

  @Test
  @DisplayName(
      "T1g INV-BC01-10 activity is written at most every 30 s: at T+29 s idleExpiresAt is unchanged, at T+31 s it moves to now + idleTimeout")
  void touchThrottle() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    Duration idle = Duration.ofMinutes(30);

    iam.clock.set(T0.plusSeconds(29));
    assertSuccess(refine(seekerToken(id, false), ref(sid)));
    assertThat(assertSuccess(iam.bus.ask(new GetCurrentSession(sid))).idleExpiresAt())
        .isEqualTo(T0.plus(idle));

    iam.clock.set(T0.plusSeconds(31));
    assertSuccess(refine(seekerToken(id, false), ref(sid)));
    assertThat(assertSuccess(iam.bus.ask(new GetCurrentSession(sid))).idleExpiresAt())
        .isEqualTo(T0.plusSeconds(31).plus(idle));
  }
}
