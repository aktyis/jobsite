package org.jobsite.identityaccess.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.TestHasher;
import org.jobsite.identityaccess.domain.service.OtpChallengeFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-01")
class OtpChallengeTest {

  static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  static final TestHasher HASHER = new TestHasher();
  static final UserAccountId ACCOUNT = new UserAccountId(UUID.randomUUID());

  static OtpChallenge open() {
    return OtpChallenge.issue(
        new OtpChallengeId(UUID.randomUUID()),
        ACCOUNT,
        OtpPurpose.ACCOUNT_ACTIVATION,
        HASHER.hash("123456"),
        T0,
        Duration.ofMinutes(5),
        5);
  }

  @Test
  @DisplayName("T-BC01-U03 the correct code before expiry consumes the challenge")
  void u03() {
    OtpChallenge c = open();
    assertThat(c.verify("123456", HASHER::matches, T0.plusSeconds(60)).isSuccess()).isTrue();
    assertThat(c.consumedAt()).isEqualTo(T0.plusSeconds(60));
    assertThat(c.isOpen()).isFalse();
  }

  @Test
  @DisplayName("T-BC01-U04 the correct code after expiry is OTP_EXPIRED and not consumed")
  void u04() {
    OtpChallenge c = open();
    assertThat(c.verify("123456", HASHER::matches, T0.plusSeconds(360)).error().code())
        .isEqualTo("IDENTITY_ACCESS_OTP_EXPIRED");
    assertThat(c.consumedAt()).isNull();
    assertThat(c.isExpired(T0.plusSeconds(299))).isFalse();
    assertThat(c.isExpired(T0.plusSeconds(300))).isTrue();
  }

  @Test
  @DisplayName("T-BC01-U05 the 5th wrong code is OTP_ATTEMPTS_EXCEEDED and invalidates")
  void u05() {
    OtpChallenge c = open();
    for (int i = 1; i <= 4; i++) {
      assertThat(c.verify("00000" + i, HASHER::matches, T0).error().code())
          .isEqualTo("IDENTITY_ACCESS_OTP_INVALID");
      assertThat(c.attemptCount()).isEqualTo(i);
    }
    assertThat(c.verify("000005", HASHER::matches, T0).error().code())
        .isEqualTo("IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED");
    assertThat(c.invalidatedAt()).isEqualTo(T0);
    assertThat(c.verify("123456", HASHER::matches, T0).error().code())
        .isEqualTo("IDENTITY_ACCESS_OTP_INVALID");
  }

  @Test
  @DisplayName("T-BC01-U06 a consumed challenge answers OTP_INVALID for the same code")
  void u06() {
    OtpChallenge c = open();
    c.verify("123456", HASHER::matches, T0);
    assertThat(c.verify("123456", HASHER::matches, T0).error().code())
        .isEqualTo("IDENTITY_ACCESS_OTP_INVALID");
    assertThat(c.verify(null, HASHER::matches, T0).isFailure()).isTrue();
  }

  @Test
  @DisplayName("invalidate and consume only affect an open challenge; matches checks state")
  void invalidateConsume() {
    OtpChallenge c = open();
    assertThat(c.matches("123456", HASHER::matches, T0)).isTrue();
    assertThat(c.matches("000000", HASHER::matches, T0)).isFalse();
    assertThat(c.matches(null, HASHER::matches, T0)).isFalse();
    assertThat(c.matches("123456", HASHER::matches, T0.plusSeconds(300))).isFalse();
    c.invalidate(T0);
    c.invalidate(T0.plusSeconds(5));
    c.consume(T0.plusSeconds(5));
    assertThat(c.invalidatedAt()).isEqualTo(T0);
    assertThat(c.consumedAt()).isNull();
    assertThat(c.matches("123456", HASHER::matches, T0)).isFalse();
    OtpChallenge d = open();
    d.consume(T0);
    d.invalidate(T0);
    assertThat(d.consumedAt()).isEqualTo(T0);
    assertThat(d.invalidatedAt()).isNull();
    assertThat(d.toString()).doesNotContain(d.secretHash());
  }

  @Test
  @DisplayName("the factory issues an open challenge with the policy TTL and only the hash")
  void factory() {
    var issued =
        OtpChallengeFactory.issue(
            new OtpChallengeId(UUID.randomUUID()),
            ACCOUNT,
            OtpPurpose.PASSWORD_RESET,
            SecuritySettings.defaults().otp(),
            () -> new OtpCode("654321"),
            HASHER,
            T0);
    OtpChallenge c = issued.challenge();
    assertThat(issued.code().value()).isEqualTo("654321");
    assertThat(c.secretHash()).isNotEqualTo("654321");
    assertThat(c.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(10)));
    assertThat(c.issuedAt()).isEqualTo(T0);
    assertThat(c.maxAttempts()).isEqualTo(5);
    assertThat(c.purpose()).isEqualTo(OtpPurpose.PASSWORD_RESET);
    assertThat(c.userAccountId()).isEqualTo(ACCOUNT);
    assertThat(c.isOpen()).isTrue();
  }
}
