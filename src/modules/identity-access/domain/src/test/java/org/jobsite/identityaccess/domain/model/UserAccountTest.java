package org.jobsite.identityaccess.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.event.AccountActivated;
import org.jobsite.identityaccess.domain.event.AccountLockedOut;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@Tag("BC-01")
class UserAccountTest {

  static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  static final UserAccountId ID =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-000000000001"));
  static final LoginIdentity IDENTITY =
      new LoginIdentity(
          EmailAddress.of("lina@example.ps").value(), MobileNumber.of("+970599000111").value());
  static final LockoutPolicy LOCKOUT = new LockoutPolicy(5, Duration.ofMinutes(15));
  static final PurgePolicy GRACE = new PurgePolicy(Duration.ofMinutes(60));

  static UserAccount pending() {
    return UserAccount.create(
        ID, AccountType.SEEKER, IDENTITY, Language.AR, Set.of(Role.JOB_SEEKER), T0);
  }

  static UserAccount active() {
    UserAccount a = pending();
    a.activate(T0);
    a.pullDomainEvents();
    return a;
  }

  static UserAccount withStatus(AccountStatus status) {
    return UserAccount.builder()
        .id(ID)
        .accountType(AccountType.SEEKER)
        .email(IDENTITY.email())
        .mobile(IDENTITY.mobile())
        .preferredLanguage(Language.AR)
        .status(status)
        .roles(Set.of(Role.JOB_SEEKER))
        .createdAt(T0)
        .build();
  }

  @Test
  @DisplayName("create: SEEKER/EMPLOYER pending, STAFF active at once")
  void create() {
    UserAccount seeker = pending();
    assertThat(seeker.status()).isEqualTo(AccountStatus.PENDING_ACTIVATION);
    assertThat(seeker.activatedAt()).isNull();
    assertThat(seeker.mobileVerified()).isFalse();
    assertThat(seeker.roles()).containsExactly(Role.JOB_SEEKER);
    assertThat(seeker.createdAt()).isEqualTo(T0);
    assertThat(seeker.email()).isEqualTo(IDENTITY.email());
    assertThat(seeker.preferredLanguage()).isEqualTo(Language.AR);
    UserAccount staff =
        UserAccount.create(ID, AccountType.STAFF, IDENTITY, Language.EN, Set.of(Role.ADMIN), T0);
    assertThat(staff.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(staff.activatedAt()).isEqualTo(T0);
    assertThat(staff.accountType()).isEqualTo(AccountType.STAFF);
    assertThat(
            UserAccount.create(ID, AccountType.EMPLOYER, IDENTITY, Language.EN, Set.of(), T0)
                .roles())
        .isEmpty();
  }

  @Test
  @DisplayName("T-BC01-U12 a PENDING_ACTIVATION account cannot log in (ACCOUNT_NOT_ACTIVATED)")
  void u12() {
    assertThat(pending().canLogIn(T0).error().code())
        .isEqualTo("IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED");
  }

  @Test
  @DisplayName("T-BC01-U13 activate: ACTIVE, mobile verified, AccountActivated raised")
  void u13() {
    UserAccount a = pending();
    assertThat(a.activate(T0.plusSeconds(5)).isSuccess()).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.mobileVerified()).isTrue();
    assertThat(a.activatedAt()).isEqualTo(T0.plusSeconds(5));
    assertThat(a.pullDomainEvents())
        .containsExactly(new AccountActivated(ID, AccountType.SEEKER, T0.plusSeconds(5)));
    assertThat(a.canLogIn(T0).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("T-BC01-U14 activating an ACTIVE account is INVALID_TRANSITION")
  void u14() {
    UserAccount a = active();
    assertThat(a.activate(T0).error().code()).isEqualTo("IDENTITY_ACCESS_INVALID_TRANSITION");
    assertThat(a.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC01-U09 the 5th failure locks for 15 min and raises AccountLockedOut once")
  void u09() {
    UserAccount a = active();
    for (int i = 0; i < 4; i++) {
      assertThat(a.recordFailedLogin(LOCKOUT, T0)).isFalse();
    }
    assertThat(a.failedLoginCount()).isEqualTo(4);
    assertThat(a.recordFailedLogin(LOCKOUT, T0)).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.LOCKED);
    assertThat(a.lockedUntil()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(a.recordFailedLogin(LOCKOUT, T0.plusSeconds(1))).isFalse();
    assertThat(a.pullDomainEvents()).containsExactly(new AccountLockedOut(ID, T0));
  }

  @Test
  @DisplayName("T-BC01-U10 LOCKED until now+10m cannot log in (ACCOUNT_LOCKED)")
  void u10() {
    UserAccount a = withStatusLockedUntil(T0.plus(Duration.ofMinutes(10)));
    assertThat(a.isLocked(T0)).isTrue();
    assertThat(a.canLogIn(T0).error().code()).isEqualTo("IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName("T-BC01-U11 an expired lock no longer blocks; success resets the counter")
  void u11() {
    UserAccount a = withStatusLockedUntil(T0.minusSeconds(1));
    assertThat(a.isLocked(T0)).isFalse();
    assertThat(a.canLogIn(T0).isSuccess()).isTrue();
    a.recordSuccessfulLogin(T0);
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.failedLoginCount()).isZero();
    assertThat(a.lockedUntil()).isNull();
  }

  @Test
  @DisplayName("a failure after an expired lock starts counting again from one")
  void failureAfterExpiredLock() {
    UserAccount a = withStatusLockedUntil(T0.minusSeconds(1));
    assertThat(a.recordFailedLogin(LOCKOUT, T0)).isFalse();
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.failedLoginCount()).isEqualTo(1);
    assertThat(a.lockedUntil()).isNull();
  }

  @Test
  @DisplayName(
      "P3-BC01-CR-B3 failures on a pending account count; at the threshold it is locked but stays PENDING_ACTIVATION")
  void pendingFailuresCount() {
    UserAccount p = pending();
    for (int i = 0; i < 4; i++) {
      assertThat(p.recordFailedLogin(LOCKOUT, T0)).isFalse();
    }
    assertThat(p.failedLoginCount()).isEqualTo(4);
    assertThat(p.isLocked(T0)).isFalse();
    assertThat(p.recordFailedLogin(LOCKOUT, T0)).isTrue();
    assertThat(p.status()).isEqualTo(AccountStatus.PENDING_ACTIVATION);
    assertThat(p.isLocked(T0)).isFalse();
    assertThat(p.lockedUntil()).isEqualTo(T0.plus(Duration.ofMinutes(15)));
    assertThat(p.isLockedSilently(T0)).isTrue();
    assertThat(p.isLockedSilently(T0.plus(Duration.ofMinutes(15)))).isFalse();
    assertThat(active().isLockedSilently(T0)).isFalse();
    assertThat(withStatusLockedUntil(T0.plus(Duration.ofMinutes(15))).isLockedSilently(T0))
        .isFalse();
    assertThat(p.recordFailedLogin(LOCKOUT, T0.plusSeconds(1))).isFalse();
    assertThat(p.failedLoginCount()).isEqualTo(5);
    assertThat(p.recordFailedLogin(LOCKOUT, T0.plus(Duration.ofMinutes(16)))).isFalse();
    assertThat(p.failedLoginCount()).isEqualTo(1);
    assertThat(p.lockedUntil()).isNull();
  }

  @Test
  @DisplayName(
      "P3-BC01-CR-B3 a lock earned while pending gates login after activation; a disabled LOCKED account answers with its status")
  void lockCarriesOverActivationNotDisable() {
    UserAccount p = pending();
    for (int i = 0; i < 5; i++) {
      p.recordFailedLogin(LOCKOUT, T0);
    }
    assertThat(p.activate(T0.plusSeconds(1)).isSuccess()).isTrue();
    assertThat(p.isLocked(T0.plusSeconds(1))).isTrue();
    assertThat(p.isLocked(T0.plus(Duration.ofMinutes(15)))).isFalse();
    UserAccount locked = withStatusLockedUntil(T0.plus(Duration.ofMinutes(15)));
    assertThat(locked.isLocked(T0)).isTrue();
    locked.disable();
    assertThat(locked.isLocked(T0)).isFalse();
    assertThat(locked.isLockedSilently(T0)).isFalse();
    assertThat(locked.lockedUntil()).isNull();
    assertThat(locked.failedLoginCount()).isZero();
    assertThat(locked.canLogIn(T0).error().code()).isEqualTo("IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  @Test
  @DisplayName("P3-BC01-CR-B3 failures on a disabled account count; purged accounts are ignored")
  void disabledFailuresCount() {
    UserAccount d = withStatus(AccountStatus.DISABLED);
    assertThat(d.recordFailedLogin(LOCKOUT, T0)).isFalse();
    assertThat(d.failedLoginCount()).isEqualTo(1);
    d.recordSuccessfulLogin(T0);
    assertThat(d.status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(d.failedLoginCount()).isEqualTo(1);
    UserAccount purged = withStatus(AccountStatus.PURGE_PENDING);
    assertThat(purged.recordFailedLogin(LOCKOUT, T0)).isFalse();
    assertThat(purged.failedLoginCount()).isZero();
  }

  private static UserAccount withStatusLockedUntil(Instant until) {
    return UserAccount.builder()
        .id(ID)
        .version(3)
        .accountType(AccountType.SEEKER)
        .email(IDENTITY.email())
        .mobile(IDENTITY.mobile())
        .preferredLanguage(Language.AR)
        .status(AccountStatus.LOCKED)
        .failedLoginCount(5)
        .lockedUntil(until)
        .createdAt(T0)
        .build();
  }

  @ParameterizedTest
  @EnumSource(
      value = AccountStatus.class,
      names = {"DISABLED", "PURGE_PENDING", "PURGED"})
  @DisplayName("T-BC01-U19 DISABLED / PURGE_PENDING / PURGED cannot log in (ACCOUNT_DISABLED)")
  void u19(AccountStatus status) {
    assertThat(withStatus(status).canLogIn(T0).error().code())
        .isEqualTo("IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  @Test
  @DisplayName("T-BC01-U20 startPurge: PURGE_PENDING, due now+60m, contact kept")
  void u20() {
    UserAccount a = active();
    UUID e1 = UUID.randomUUID();
    UUID corr = UUID.randomUUID();
    assertThat(a.startPurge(GRACE, T0, e1, corr)).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.PURGE_PENDING);
    assertThat(a.purgeDueAt()).isEqualTo(T0.plus(Duration.ofMinutes(60)));
    assertThat(a.purgeRequestedAt()).isEqualTo(T0);
    assertThat(a.purgeCausationEventId()).isEqualTo(e1);
    assertThat(a.purgeCorrelationId()).isEqualTo(corr);
    assertThat(a.email()).isNotNull();
    assertThat(a.mobile()).isNotNull();
  }

  @Test
  @DisplayName("T-BC01-U21 completePurge: PURGED, contact erased, purgedAt = now")
  void u21() {
    UserAccount a = active();
    a.startPurge(GRACE, T0, UUID.randomUUID(), UUID.randomUUID());
    assertThat(a.completePurge(T0.plusSeconds(3600)).isSuccess()).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.PURGED);
    assertThat(a.email()).isNull();
    assertThat(a.mobile()).isNull();
    assertThat(a.purgedAt()).isEqualTo(T0.plusSeconds(3600));
    assertThat(a.completePurge(T0).error().code()).isEqualTo("IDENTITY_ACCESS_INVALID_TRANSITION");
    assertThat(active().completePurge(T0).isFailure()).isTrue();
  }

  @Test
  @DisplayName("T-BC01-U22 a second startPurge changes nothing (due stays T)")
  void u22() {
    UserAccount a = active();
    UUID e1 = UUID.randomUUID();
    a.startPurge(GRACE, T0, e1, UUID.randomUUID());
    assertThat(a.startPurge(GRACE, T0.plusSeconds(600), UUID.randomUUID(), UUID.randomUUID()))
        .isFalse();
    assertThat(a.purgeDueAt()).isEqualTo(T0.plus(Duration.ofMinutes(60)));
    assertThat(a.purgeCausationEventId()).isEqualTo(e1);
    UserAccount purged = withStatus(AccountStatus.PURGED);
    assertThat(purged.startPurge(GRACE, T0, e1, e1)).isFalse();
    assertThat(purged.status()).isEqualTo(AccountStatus.PURGED);
  }

  @Test
  @DisplayName("startPurge works from PENDING_ACTIVATION, LOCKED and DISABLED")
  void purgeFromAnyLiveStatus() {
    for (AccountStatus s :
        new AccountStatus[] {
          AccountStatus.PENDING_ACTIVATION, AccountStatus.LOCKED, AccountStatus.DISABLED
        }) {
      UserAccount a = withStatus(s);
      assertThat(a.startPurge(GRACE, T0, UUID.randomUUID(), null)).isTrue();
      assertThat(a.status()).isEqualTo(AccountStatus.PURGE_PENDING);
    }
  }

  @Test
  @DisplayName("T-BC01-U25 an ACTIVE account is not deletable as unactivated")
  void u25() {
    assertThat(active().assertDeletableUnactivated().error().code())
        .isEqualTo("IDENTITY_ACCESS_INVALID_TRANSITION");
    assertThat(pending().assertDeletableUnactivated().isSuccess()).isTrue();
  }

  @Test
  @DisplayName("unlock: LOCKED → ACTIVE with counter reset; pending is INVALID_TRANSITION")
  void unlock() {
    UserAccount a = withStatusLockedUntil(T0.plusSeconds(600));
    assertThat(a.unlock().isSuccess()).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.failedLoginCount()).isZero();
    assertThat(a.lockedUntil()).isNull();
    assertThat(active().unlock().isSuccess()).isTrue();
    assertThat(pending().unlock().error().code()).isEqualTo("IDENTITY_ACCESS_INVALID_TRANSITION");
    assertThat(withStatus(AccountStatus.DISABLED).unlock().isFailure()).isTrue();
  }

  @Test
  @DisplayName("disable / enable are idempotent and refuse pending and purge states")
  void disableEnable() {
    UserAccount a = active();
    assertThat(a.disable().value()).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.DISABLED);
    assertThat(a.disable().value()).isFalse();
    assertThat(a.enable().value()).isTrue();
    assertThat(a.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(a.enable().value()).isFalse();
    UserAccount locked = withStatusLockedUntil(T0.plusSeconds(600));
    assertThat(locked.disable().value()).isTrue();
    assertThat(locked.enable().value()).isTrue();
    assertThat(locked.failedLoginCount()).isZero();
    assertThat(locked.lockedUntil()).isNull();
    assertThat(withStatusLockedUntil(T0).enable().value()).isFalse();
    for (AccountStatus s :
        new AccountStatus[] {
          AccountStatus.PENDING_ACTIVATION, AccountStatus.PURGE_PENDING, AccountStatus.PURGED
        }) {
      assertThat(withStatus(s).disable().error().code())
          .isEqualTo("IDENTITY_ACCESS_INVALID_TRANSITION");
      assertThat(withStatus(s).enable().isFailure()).isTrue();
    }
  }

  @Test
  @DisplayName("roles, email verification and MFA flags")
  void rolesAndFlags() {
    UserAccount a = active();
    assertThat(a.grantRole(Role.JOB_SEEKER)).isFalse();
    assertThat(a.revokeRole(Role.JOB_SEEKER)).isTrue();
    assertThat(a.revokeRole(Role.JOB_SEEKER)).isFalse();
    assertThat(a.grantRole(Role.JOB_SEEKER)).isTrue();
    assertThat(a.roles()).containsExactly(Role.JOB_SEEKER);
    a.markEmailVerified();
    a.enableMfa();
    assertThat(a.emailVerified()).isTrue();
    assertThat(a.mfaEnabled()).isTrue();
    assertThat(a.toString()).doesNotContain("lina").doesNotContain("+970");
  }
}
