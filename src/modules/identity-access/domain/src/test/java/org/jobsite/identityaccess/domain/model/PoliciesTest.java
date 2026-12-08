package org.jobsite.identityaccess.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("BC-01")
class PoliciesTest {

  private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  private static final PasswordPolicy DEFAULT = new PasswordPolicy(8, true, true, true, false);

  private static RawPassword pw(String s) {
    return new RawPassword(s.toCharArray());
  }

  @Test
  @DisplayName("T-BC01-U01 'abc' fails MIN_LENGTH, UPPER, DIGIT; the error lists them")
  void u01() {
    assertThat(DEFAULT.failedRules(pw("abc")))
        .containsExactly(PasswordRule.MIN_LENGTH, PasswordRule.UPPER, PasswordRule.DIGIT);
    Result<Void> r = DEFAULT.check(pw("abc"));
    assertThat(r.error().code()).isEqualTo("IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertThat(r.error().message()).contains("MIN_LENGTH, UPPER, DIGIT").doesNotContain("abc");
  }

  @Test
  @DisplayName("T-BC01-U02 'Abcdefg1' satisfies the default policy")
  void u02() {
    assertThat(DEFAULT.check(pw("Abcdefg1")).isSuccess()).isTrue();
    assertThat(DEFAULT.failedRules(pw("Abcdefg1"))).isEmpty();
  }

  @Test
  @DisplayName("password policy: lower and symbol rules, null password, min length >= 8")
  void passwordRules() {
    PasswordPolicy strict = new PasswordPolicy(10, true, true, true, true);
    assertThat(strict.failedRules(pw("ABCDEFGHI1")))
        .containsExactly(PasswordRule.LOWER, PasswordRule.SYMBOL);
    assertThat(strict.failedRules(pw("Abcdefgh1!"))).isEmpty();
    assertThat(strict.failedRules(pw("Abcdefg1!"))).containsExactly(PasswordRule.MIN_LENGTH);
    assertThat(strict.failedRules(null)).contains(PasswordRule.MIN_LENGTH);
    assertThat(new PasswordPolicy(8, false, false, false, false).failedRules(pw("        ")))
        .isEmpty();
    assertThat(DEFAULT.failedRules(pw("Abcdefg1")).size()).isZero();
    assertThat(new PasswordPolicy(8, true, true, true, false).failedRules(pw("12345678")))
        .containsExactly(PasswordRule.UPPER, PasswordRule.LOWER);
    assertThatThrownBy(() -> new PasswordPolicy(7, true, true, true, false))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new PasswordPolicy(8, true, true, true, false).minLength()).isEqualTo(8);
  }

  @Test
  @DisplayName("T-BC01-U07 a resend 30 s after the last issue (min 60 s) is rate limited")
  void u07() {
    OtpPolicy policy = SecuritySettings.defaults().otp();
    Result<Void> r = OtpResendPolicy.mayResend(policy, List.of(T0), T0.plusSeconds(30));
    assertThat(r.error().code()).isEqualTo("IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.RATE_LIMITED);
    assertThat(OtpResendPolicy.mayResend(policy, List.of(T0), T0.plusSeconds(60)).isSuccess())
        .isTrue();
    assertThat(OtpResendPolicy.mayResend(policy, List.of(T0), T0.plusSeconds(59)).isFailure())
        .isTrue();
  }

  @Test
  @DisplayName("T-BC01-U08 five issues in the last hour (max 5) block a sixth until one ages out")
  void u08() {
    OtpPolicy policy = SecuritySettings.defaults().otp();
    List<Instant> issues =
        List.of(
            T0, T0.plusSeconds(61), T0.plusSeconds(122), T0.plusSeconds(183), T0.plusSeconds(244));
    assertThat(OtpResendPolicy.mayResend(policy, issues, T0.plusSeconds(400)).isFailure()).isTrue();
    assertThat(OtpResendPolicy.mayResend(policy, issues.subList(0, 4), T0.plusSeconds(400)))
        .matches(Result::isSuccess);
    assertThat(OtpResendPolicy.mayResend(policy, issues, T0.plusSeconds(3600)).isFailure())
        .isTrue();
    assertThat(OtpResendPolicy.mayResend(policy, issues, T0.plusSeconds(3601)).isSuccess())
        .isTrue();
    assertThat(OtpResendPolicy.windowStart(T0)).isEqualTo(T0.minus(Duration.ofHours(1)));
  }

  @Test
  @DisplayName("lockout policy: threshold, lock end, lock in force strictly before lockedUntil")
  void lockout() {
    LockoutPolicy p = new LockoutPolicy(5, Duration.ofMinutes(15));
    assertThat(p.shouldLock(4)).isFalse();
    assertThat(p.shouldLock(5)).isTrue();
    assertThat(p.shouldLock(6)).isTrue();
    assertThat(p.lockUntil(T0)).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(LockoutPolicy.isLocked(T0.plusSeconds(1), T0)).isTrue();
    assertThat(LockoutPolicy.isLocked(T0, T0)).isFalse();
    assertThat(LockoutPolicy.isLocked(null, T0)).isFalse();
    assertThatThrownBy(() -> new LockoutPolicy(0, Duration.ofMinutes(1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new LockoutPolicy(1, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new LockoutPolicy(1, Duration.ofMinutes(-1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-BC01-U15 MFA is required for any administrative role only")
  void u15() {
    assertThat(MfaPolicy.requiresMfa(Set.of(Role.CONTENT_EDITOR))).isTrue();
    assertThat(MfaPolicy.requiresMfa(Set.of(Role.ADMIN, Role.PARTNER))).isTrue();
    assertThat(MfaPolicy.requiresMfa(Set.of(Role.JOB_SEEKER))).isFalse();
    assertThat(MfaPolicy.requiresMfa(Set.of(Role.EMPLOYER_OWNER))).isFalse();
    assertThat(MfaPolicy.requiresMfa(Set.of())).isFalse();
  }

  @Test
  @DisplayName("session policy: next expiry and warning time; warning must be shorter")
  void session() {
    SessionPolicy p = new SessionPolicy(Duration.ofMinutes(30), Duration.ofMinutes(2));
    assertThat(p.nextIdleExpiry(T0)).isEqualTo(T0.plus(Duration.ofMinutes(30)));
    assertThat(p.warnAt(T0)).isEqualTo(T0.minusSeconds(120));
    assertThatThrownBy(() -> new SessionPolicy(Duration.ofMinutes(1), Duration.ofMinutes(1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("purge policy: due at now + grace, grace within 0..1440 min")
  void purge() {
    assertThat(new PurgePolicy(Duration.ofMinutes(60)).dueAt(T0))
        .isEqualTo(T0.plus(Duration.ofMinutes(60)));
    assertThat(new PurgePolicy(Duration.ZERO).dueAt(T0)).isEqualTo(T0);
    assertThat(new PurgePolicy(Duration.ofDays(1)).contactGrace()).isEqualTo(Duration.ofDays(1));
    assertThatThrownBy(() -> new PurgePolicy(Duration.ofMinutes(1441)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PurgePolicy(Duration.ofMinutes(-1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("T-BC01-U17 a SEEKER account cannot get ADMIN")
  void u17() {
    for (CallerKind caller : CallerKind.values()) {
      assertThat(
              RoleAssignmentPolicy.canAssign(
                      AccountType.SEEKER, Set.of(Role.JOB_SEEKER), Role.ADMIN, caller)
                  .error()
                  .code())
          .isEqualTo("IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    }
  }

  @Test
  @DisplayName(
      "T-BC01-U24 EMPLOYER without role: RECRUITER ok, ADMIN not; with OWNER a RECRUITER is refused")
  void u24() {
    assertThat(
            ok(
                AccountType.EMPLOYER,
                Set.of(),
                Role.EMPLOYER_RECRUITER,
                CallerKind.EMPLOYER_MEMBERSHIP))
        .isTrue();
    assertThat(ok(AccountType.EMPLOYER, Set.of(), Role.ADMIN, CallerKind.EMPLOYER_MEMBERSHIP))
        .isFalse();
    assertThat(
            ok(
                AccountType.EMPLOYER,
                Set.of(Role.EMPLOYER_OWNER),
                Role.EMPLOYER_RECRUITER,
                CallerKind.EMPLOYER_MEMBERSHIP))
        .isFalse();
    assertThat(
            ok(
                AccountType.EMPLOYER,
                Set.of(Role.EMPLOYER_OWNER),
                Role.EMPLOYER_OWNER,
                CallerKind.EMPLOYER_MEMBERSHIP))
        .isTrue();
    assertThat(
            ok(
                AccountType.SEEKER,
                Set.of(),
                Role.EMPLOYER_RECRUITER,
                CallerKind.EMPLOYER_MEMBERSHIP))
        .isFalse();
  }

  @Test
  @DisplayName("role policy: provisioning and ADMIN rules per account type (INV-12, Q-BC01-P10)")
  void roleRules() {
    assertThat(ok(AccountType.SEEKER, Set.of(), Role.JOB_SEEKER, CallerKind.PROVISIONING)).isTrue();
    assertThat(ok(AccountType.EMPLOYER, Set.of(), Role.EMPLOYER_OWNER, CallerKind.PROVISIONING))
        .isTrue();
    assertThat(ok(AccountType.EMPLOYER, Set.of(), Role.JOB_SEEKER, CallerKind.PROVISIONING))
        .isFalse();
    assertThat(ok(AccountType.STAFF, Set.of(), Role.CONTENT_EDITOR, CallerKind.PROVISIONING))
        .isTrue();
    assertThat(ok(AccountType.STAFF, Set.of(), Role.JOB_SEEKER, CallerKind.PROVISIONING)).isFalse();
    assertThat(ok(AccountType.STAFF, Set.of(), Role.PARTNER, CallerKind.ADMIN)).isTrue();
    assertThat(ok(AccountType.STAFF, Set.of(), Role.EMPLOYER_OWNER, CallerKind.ADMIN)).isFalse();
    assertThat(ok(AccountType.EMPLOYER, Set.of(), Role.ADMIN, CallerKind.ADMIN)).isFalse();
    assertThat(ok(AccountType.STAFF, Set.of(), Role.GUEST, CallerKind.ADMIN)).isFalse();
    assertThat(ok(AccountType.STAFF, Set.of(), null, CallerKind.ADMIN)).isFalse();
    assertThat(RoleAssignmentPolicy.isEmployerRole(Role.EMPLOYER_OWNER)).isTrue();
    assertThat(RoleAssignmentPolicy.isEmployerRole(Role.ADMIN)).isFalse();
    assertThat(RoleAssignmentPolicy.isStaffRole(Role.PARTNER)).isTrue();
    assertThat(RoleAssignmentPolicy.isStaffRole(Role.JOB_SEEKER)).isFalse();
  }

  private static boolean ok(AccountType t, Set<Role> current, Role r, CallerKind c) {
    return RoleAssignmentPolicy.canAssign(t, current, r, c).isSuccess();
  }

  @Test
  @DisplayName("OTP policy: TTL per purpose and positive limits")
  void otp() {
    OtpPolicy p = SecuritySettings.defaults().otp();
    assertThat(p.ttlOf(OtpPurpose.ACCOUNT_ACTIVATION)).isEqualTo(Duration.ofMinutes(5));
    assertThat(p.ttlOf(OtpPurpose.PASSWORD_RESET)).isEqualTo(Duration.ofMinutes(10));
    assertThat(p.ttlOf(OtpPurpose.EMAIL_VERIFICATION)).isEqualTo(Duration.ofHours(24));
    assertThat(p.ttlOf(OtpPurpose.MFA_LOGIN)).isEqualTo(Duration.ofMinutes(5));
    assertThatThrownBy(() ->
            new OtpPolicy(
                6, Duration.ofMinutes(1), 0, Duration.ZERO, 1, Duration.ZERO, Duration.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("security settings: §11 defaults, stored values, invalid stored values fall back")
  void settings() {
    SecuritySettings d = SecuritySettings.defaults();
    assertThat(d.password()).isEqualTo(new PasswordPolicy(8, true, true, true, false));
    assertThat(d.lockout()).isEqualTo(new LockoutPolicy(5, Duration.ofMinutes(15)));
    assertThat(d.otp())
        .isEqualTo(
            new OtpPolicy(
                6,
                Duration.ofMinutes(5),
                5,
                Duration.ofSeconds(60),
                5,
                Duration.ofMinutes(10),
                Duration.ofHours(24)));
    assertThat(d.session())
        .isEqualTo(new SessionPolicy(Duration.ofMinutes(30), Duration.ofMinutes(2)));
    assertThat(d.purge()).isEqualTo(new PurgePolicy(Duration.ofMinutes(60)));
    assertThat(d.accessLogRetention()).isEqualTo(Duration.ofDays(365));

    SecuritySettings s =
        SecuritySettings.from(
            Map.of(
                "identity-access.password-min-length", "12",
                "identity-access.password-require-symbol", "TRUE",
                "identity-access.lockout-max-failed-attempts", "abc",
                "identity-access.session-timeout-minutes", "5",
                "identity-access.session-warning-seconds", "300"));
    assertThat(s.password()).isEqualTo(new PasswordPolicy(12, true, true, true, true));
    assertThat(s.lockout().maxFailedAttempts()).isEqualTo(5);
    assertThat(s.session())
        .isEqualTo(new SessionPolicy(Duration.ofMinutes(5), Duration.ofMinutes(2)));
  }

  @ParameterizedTest
  @EnumSource(SecuritySettingKey.class)
  @DisplayName("every key validates its default and rejects garbage")
  void keyDefaults(SecuritySettingKey key) {
    assertThat(key.validate(key.defaultValue()).value()).isEqualTo(key.defaultValue());
    assertThat(key.validate("garbage").error().code()).isEqualTo("IDENTITY_ACCESS_SETTING_INVALID");
    assertThat(key.validate(null).isFailure()).isTrue();
    assertThat(SecuritySettingKey.byKey(key.key())).contains(key);
    assertThat(key.key()).startsWith(SecuritySettingKey.PREFIX);
  }

  @Test
  @DisplayName("integer keys enforce their range inclusively; booleans are case-insensitive")
  void keyRanges() {
    SecuritySettingKey k = SecuritySettingKey.PASSWORD_MIN_LENGTH;
    assertThat(k.validate("7").isFailure()).isTrue();
    assertThat(k.validate("8").value()).isEqualTo("8");
    assertThat(k.validate(" 64 ").value()).isEqualTo("64");
    assertThat(k.validate("65").isFailure()).isTrue();
    assertThat(SecuritySettingKey.PASSWORD_REQUIRE_DIGIT.validate("False").value())
        .isEqualTo("false");
    assertThat(SecuritySettingKey.PASSWORD_REQUIRE_DIGIT.validate("maybe").isFailure()).isTrue();
    assertThat(SecuritySettingKey.byKey("identity-access.nope")).isEmpty();
    assertThat(SecuritySettingKey.values()).hasSize(17);
  }

  @Test
  @DisplayName("S6 a password over 64 characters or 72 UTF-8 bytes fails MAX_LENGTH")
  void maxLength() {
    PasswordPolicy policy = new PasswordPolicy(8, false, false, false, false);
    assertThat(policy.failedRules(pw("a".repeat(64)))).isEmpty();
    assertThat(policy.failedRules(pw("a".repeat(65)))).containsExactly(PasswordRule.MAX_LENGTH);
    assertThat(policy.failedRules(pw("\u0628".repeat(36)))).isEmpty();
    assertThat(policy.failedRules(pw("\u0628".repeat(37))))
        .containsExactly(PasswordRule.MAX_LENGTH);
  }
}
