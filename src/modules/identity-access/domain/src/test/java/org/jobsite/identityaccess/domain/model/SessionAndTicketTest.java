package org.jobsite.identityaccess.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.TestHasher;
import org.jobsite.identityaccess.domain.policy.SessionPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-01")
class SessionAndTicketTest {

  static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  static final SessionPolicy POLICY =
      new SessionPolicy(Duration.ofMinutes(30), Duration.ofMinutes(2));
  static final UserAccountId ACCOUNT = new UserAccountId(UUID.randomUUID());

  @Test
  @DisplayName("T-BC01-U16 a session past idleExpiresAt is expired")
  void u16() {
    UserSession s = UserSession.start(new SessionId(UUID.randomUUID()), ACCOUNT, false, POLICY, T0);
    assertThat(s.idleExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(30)));
    assertThat(s.isIdleExpired(T0.plus(Duration.ofMinutes(30)))).isFalse();
    assertThat(s.isIdleExpired(T0.plus(Duration.ofMinutes(30)).plusSeconds(1))).isTrue();
    assertThat(s.isActive(T0)).isTrue();
    assertThat(s.isActive(T0.plus(Duration.ofMinutes(31)))).isFalse();
  }

  @Test
  @DisplayName("touch moves the idle expiry; end is once only")
  void touchAndEnd() {
    UserSession s = UserSession.start(new SessionId(UUID.randomUUID()), ACCOUNT, true, POLICY, T0);
    s.touch(POLICY, T0.plusSeconds(600));
    assertThat(s.lastSeenAt()).isEqualTo(T0.plusSeconds(600));
    assertThat(s.idleExpiresAt()).isEqualTo(T0.plusSeconds(600).plus(Duration.ofMinutes(30)));
    assertThat(s.mfaVerified()).isTrue();
    assertThat(s.createdAt()).isEqualTo(T0);
    assertThat(s.end(SessionEndReason.LOGOUT, T0.plusSeconds(700))).isTrue();
    assertThat(s.end(SessionEndReason.REVOKED, T0.plusSeconds(800))).isFalse();
    assertThat(s.endReason()).isEqualTo(SessionEndReason.LOGOUT);
    assertThat(s.endedAt()).isEqualTo(T0.plusSeconds(700));
    assertThat(s.isActive(T0.plusSeconds(701))).isFalse();
    assertThat(s.userAccountId()).isEqualTo(ACCOUNT);
  }

  @Test
  @DisplayName("an enrollment ticket is single use, 10 minutes, and needs the right secret")
  void ticket() {
    TestHasher hasher = new TestHasher();
    MfaEnrollmentTicket t =
        MfaEnrollmentTicket.issue(UUID.randomUUID(), ACCOUNT, hasher.hash("s3cret"), T0);
    assertThat(t.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(10)));
    assertThat(t.isUsable("s3cret", hasher, T0)).isTrue();
    assertThat(t.isUsable("other", hasher, T0)).isFalse();
    assertThat(t.isUsable(null, hasher, T0)).isFalse();
    assertThat(t.isUsable("s3cret", hasher, T0.plus(Duration.ofMinutes(10)))).isFalse();
    t.consume(T0.plusSeconds(1));
    t.consume(T0.plusSeconds(2));
    assertThat(t.consumedAt()).isEqualTo(T0.plusSeconds(1));
    assertThat(t.isUsable("s3cret", hasher, T0)).isFalse();
    assertThat(t.toString()).doesNotContain(t.tokenHash());
  }

  @Test
  @DisplayName("T-BC01-U23 MobileNumber accepts +97059x/+97256x and rejects other formats")
  void u23() {
    assertThat(MobileNumber.of("+970599123456").isSuccess()).isTrue();
    assertThat(MobileNumber.of(" +972569123456 ").value().value()).isEqualTo("+972569123456");
    for (String bad : new String[] {"+970499123456", "0599123456", "+97059912345", null}) {
      assertThat(MobileNumber.of(bad).error().code()).isEqualTo("IDENTITY_ACCESS_INVALID_MOBILE");
    }
  }

  @Test
  @DisplayName("T-BC01-U18 RawPassword and OtpCode print as ***; tokens and login names masked")
  void u18() {
    assertThat(new RawPassword("Passw0rd".toCharArray()).toString()).isEqualTo("***");
    assertThat(new OtpCode("123456").toString()).isEqualTo("***");
    assertThat(new IssuedTokens("a", "b", T0).toString()).doesNotContain("=a,");
    assertThat(new MfaEnrollment("otpauth://x", "SECRET").toString()).doesNotContain("SECRET");
    assertThat(new LoginName("lina@example.ps").toString()).doesNotContain("lina");
    assertThat(new RawPassword("ab".toCharArray()))
        .isEqualTo(new RawPassword("ab".toCharArray()))
        .hasSameHashCodeAs(new RawPassword("ab".toCharArray()));
    assertThat(new RawPassword("ab".toCharArray()).length()).isEqualTo(2);
    assertThat(new RawPassword(null).length()).isZero();
  }

  @Test
  @DisplayName("EmailAddress normalizes and validates; LoginName resolves email or mobile")
  void emailAndLoginName() {
    assertThat(EmailAddress.of(" Lina@Example.PS ").value().value()).isEqualTo("lina@example.ps");
    for (String bad : new String[] {"not-an-email", "a@b@example.ps", null, "a@b"}) {
      assertThat(EmailAddress.of(bad).error().code()).isEqualTo("IDENTITY_ACCESS_INVALID_EMAIL");
    }
    assertThat(EmailAddress.of("a".repeat(250) + "@x.ps").isFailure()).isTrue();
    assertThat(new LoginName("Lina@Example.ps").email())
        .contains(new EmailAddress("lina@example.ps"));
    assertThat(new LoginName("Lina@Example.ps").mobile()).isEmpty();
    assertThat(new LoginName("+970599123456").mobile()).contains(new MobileNumber("+970599123456"));
    assertThat(new LoginName("+970599123456").email()).isEmpty();
    assertThat(new LoginName("garbage").mobile()).isEmpty();
    assertThat(new LoginName(null).email()).isEmpty();
    assertThat(new LoginName(null).mobile()).isEmpty();
  }

  @Test
  @DisplayName("IP literals parse, host names do not (no DNS lookup); access log entry caps UA")
  void ipAndEntry() {
    assertThat(IpAddresses.parse("203.0.113.7").getHostAddress()).isEqualTo("203.0.113.7");
    assertThat(IpAddresses.parse("::1")).isNotNull();
    assertThat(IpAddresses.parse("example.com")).isNull();
    assertThat(IpAddresses.parse("999.1.1.1")).isNull();
    assertThat(IpAddresses.parse(null)).isNull();
    AccessLogEntry e =
        new AccessLogEntry(
            new AccessLogEntryId(UUID.randomUUID()),
            T0,
            AccessEventType.LOGIN_FAILED,
            ACCOUNT,
            null,
            null,
            "x".repeat(300),
            AccessOutcome.FAILURE,
            null);
    assertThat(e.userAgent()).hasSize(256);
    assertThatThrownBy(() ->
            new AccessLogEntry(
                new AccessLogEntryId(UUID.randomUUID()),
                T0,
                null,
                null,
                null,
                null,
                null,
                AccessOutcome.SUCCESS,
                null))
        .isInstanceOf(NullPointerException.class);
  }
}
