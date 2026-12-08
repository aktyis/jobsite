package org.jobsite.identityaccess.domain.model;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.event.AccountActivated;
import org.jobsite.identityaccess.domain.event.AccountLockedOut;

/**
 * The local account record (package §5.2): status machine, lockout, roles, purge. Methods receive
 * {@code Instant now}; expected failures are {@link Result}s.
 */
public final class UserAccount extends AggregateRoot<UserAccountId> {

  private final AccountType accountType;
  private EmailAddress email;
  private MobileNumber mobile;
  private final Language preferredLanguage;
  private AccountStatus status;
  private boolean emailVerified;
  private boolean mobileVerified;
  private boolean mfaEnabled;
  private int failedLoginCount;
  private Instant lockedUntil;
  private final Set<Role> roles;
  private Instant purgeRequestedAt;
  private Instant purgeDueAt;
  private UUID purgeCausationEventId;
  private UUID purgeCorrelationId;
  private final Instant createdAt;
  private Instant activatedAt;
  private Instant purgedAt;

  private UserAccount(Builder b) {
    super(b.id, b.version);
    this.accountType = Objects.requireNonNull(b.accountType, "accountType");
    this.email = b.email;
    this.mobile = b.mobile;
    this.preferredLanguage = Objects.requireNonNull(b.preferredLanguage, "preferredLanguage");
    this.status = Objects.requireNonNull(b.status, "status");
    this.emailVerified = b.emailVerified;
    this.mobileVerified = b.mobileVerified;
    this.mfaEnabled = b.mfaEnabled;
    this.failedLoginCount = b.failedLoginCount;
    this.lockedUntil = b.lockedUntil;
    this.roles = b.roles == null ? EnumSet.noneOf(Role.class) : copy(b.roles);
    this.purgeRequestedAt = b.purgeRequestedAt;
    this.purgeDueAt = b.purgeDueAt;
    this.purgeCausationEventId = b.purgeCausationEventId;
    this.purgeCorrelationId = b.purgeCorrelationId;
    this.createdAt = Objects.requireNonNull(b.createdAt, "createdAt");
    this.activatedAt = b.activatedAt;
    this.purgedAt = b.purgedAt;
  }

  private static Set<Role> copy(Set<Role> roles) {
    return roles.isEmpty() ? EnumSet.noneOf(Role.class) : EnumSet.copyOf(roles);
  }

  /**
   * A new account: SEEKER / EMPLOYER start {@code PENDING_ACTIVATION}, STAFF starts {@code ACTIVE}
   * (G-XQ-13).
   */
  public static UserAccount create(
      UserAccountId id,
      AccountType type,
      LoginIdentity identity,
      Language language,
      Set<Role> initialRoles,
      Instant now) {
    Objects.requireNonNull(identity, "identity");
    boolean staff = type == AccountType.STAFF;
    return builder()
        .id(id)
        .accountType(type)
        .email(identity.email())
        .mobile(identity.mobile())
        .preferredLanguage(language)
        .status(staff ? AccountStatus.ACTIVE : AccountStatus.PENDING_ACTIVATION)
        .roles(initialRoles)
        .createdAt(now)
        .activatedAt(staff ? now : null)
        .build();
  }

  /** Starts a builder for rehydration from persistence. */
  public static Builder builder() {
    return new Builder();
  }

  // ------------------------------------------------------------------ activation

  /** {@code PENDING_ACTIVATION → ACTIVE}, raising {@link AccountActivated} (INV-BC01-04). */
  public Result<Void> activate(Instant now) {
    if (status != AccountStatus.PENDING_ACTIVATION) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    status = AccountStatus.ACTIVE;
    mobileVerified = true;
    activatedAt = now;
    raise(new AccountActivated(id(), accountType, now));
    return Result.success();
  }

  /** Only a pending account may be deleted by the compensation (INV-BC01-19). */
  public Result<Void> assertDeletableUnactivated() {
    return status == AccountStatus.PENDING_ACTIVATION
        ? Result.success()
        : Result.failure(IdentityAccessErrors.invalidTransition());
  }

  // ------------------------------------------------------------------ login and lockout

  /**
   * Whether a lock gates login at {@code now} (P3-BC01-CR-B3): a LOCKED account, or an account
   * activated while its pre-activation failures still hold a lock. PENDING_ACTIVATION and DISABLED
   * keep password-first and answer with their own status.
   */
  public boolean isLocked(Instant now) {
    return (status == AccountStatus.LOCKED || status == AccountStatus.ACTIVE) && lockInForce(now);
  }

  /**
   * A lock in force on a PENDING_ACTIVATION or DISABLED account (P3-BC01-CR-R1): login answers
   * {@code INVALID_CREDENTIALS} whatever the password, like an unknown name, so the status never
   * confirms a guessed password.
   */
  public boolean isLockedSilently(Instant now) {
    return (status == AccountStatus.PENDING_ACTIVATION || status == AccountStatus.DISABLED)
        && lockInForce(now);
  }

  private boolean lockInForce(Instant now) {
    return lockedUntil != null && LockoutPolicy.isLocked(lockedUntil, now);
  }

  /**
   * Whether the account may get a session at {@code now} (INV-BC01-03, 07, 16): {@code
   * ACCOUNT_NOT_ACTIVATED}, {@code ACCOUNT_LOCKED} or {@code ACCOUNT_DISABLED}. An expired lock no
   * longer blocks (lazy unlock).
   */
  public Result<Void> canLogIn(Instant now) {
    return switch (status) {
      case ACTIVE -> Result.success();
      case LOCKED ->
          isLocked(now) ? Result.failure(IdentityAccessErrors.accountLocked()) : Result.success();
      case PENDING_ACTIVATION -> Result.failure(IdentityAccessErrors.accountNotActivated());
      case DISABLED, PURGE_PENDING, PURGED ->
          Result.failure(IdentityAccessErrors.accountDisabled());
    };
  }

  /**
   * Counts a failed login on an ACTIVE (or lock-expired), PENDING_ACTIVATION or DISABLED account
   * (P3-BC01-CR-B3); at the threshold an ACTIVE account becomes {@code LOCKED}, the others keep
   * their status with a lock time, and {@link AccountLockedOut} is raised once per lock
   * (INV-BC01-07). Failures during a lock are not counted.
   *
   * @return {@code true} if this failure locked the account
   */
  public boolean recordFailedLogin(LockoutPolicy policy, Instant now) {
    if (lockedUntil != null && !lockInForce(now)) {
      if (status == AccountStatus.LOCKED) {
        status = AccountStatus.ACTIVE;
      }
      failedLoginCount = 0;
      lockedUntil = null;
    }
    boolean counted =
        status == AccountStatus.ACTIVE
            || status == AccountStatus.PENDING_ACTIVATION
            || status == AccountStatus.DISABLED;
    if (!counted || lockInForce(now)) {
      return false;
    }
    failedLoginCount++;
    if (!policy.shouldLock(failedLoginCount)) {
      return false;
    }
    if (status == AccountStatus.ACTIVE) {
      status = AccountStatus.LOCKED;
    }
    lockedUntil = policy.lockUntil(now);
    raise(new AccountLockedOut(id(), now));
    return true;
  }

  /** A full login: resets the counter and lifts an expired lock (U11). */
  public void recordSuccessfulLogin(Instant now) {
    if (status == AccountStatus.LOCKED && !isLocked(now)) {
      status = AccountStatus.ACTIVE;
    }
    if (status == AccountStatus.ACTIVE) {
      failedLoginCount = 0;
      lockedUntil = null;
    }
  }

  /** Admin unlock: {@code LOCKED → ACTIVE}; on ACTIVE only the counter is reset. */
  public Result<Void> unlock() {
    if (status != AccountStatus.LOCKED && status != AccountStatus.ACTIVE) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    status = AccountStatus.ACTIVE;
    failedLoginCount = 0;
    lockedUntil = null;
    return Result.success();
  }

  /**
   * {@code ACTIVE / LOCKED → DISABLED}; idempotent on DISABLED (G-XQ-11).
   *
   * @return {@code true} if the status changed
   */
  public Result<Boolean> disable() {
    return switch (status) {
      case DISABLED -> Result.success(false);
      case ACTIVE, LOCKED -> {
        // the admin decision supersedes a failed-login lock: DISABLED answers for itself (AC-36)
        status = AccountStatus.DISABLED;
        failedLoginCount = 0;
        lockedUntil = null;
        yield Result.success(true);
      }
      case PENDING_ACTIVATION, PURGE_PENDING, PURGED ->
          Result.failure(IdentityAccessErrors.invalidTransition());
    };
  }

  /**
   * {@code DISABLED → ACTIVE}; idempotent on ACTIVE and LOCKED (G-XQ-11).
   *
   * @return {@code true} if the status changed
   */
  public Result<Boolean> enable() {
    return switch (status) {
      case ACTIVE, LOCKED -> Result.success(false);
      case DISABLED -> {
        status = AccountStatus.ACTIVE;
        failedLoginCount = 0;
        lockedUntil = null;
        yield Result.success(true);
      }
      case PENDING_ACTIVATION, PURGE_PENDING, PURGED ->
          Result.failure(IdentityAccessErrors.invalidTransition());
    };
  }

  // ------------------------------------------------------------------ purge

  /**
   * #8: any status before PURGE_PENDING goes to {@code PURGE_PENDING} with {@code purgeDueAt = now
   * + grace}; a second start changes nothing (INV-BC01-17, U22).
   *
   * @return {@code true} if the purge started now
   */
  public boolean startPurge(
      PurgePolicy policy, Instant now, UUID causationEventId, UUID correlationId) {
    if (status == AccountStatus.PURGE_PENDING || status == AccountStatus.PURGED) {
      return false;
    }
    status = AccountStatus.PURGE_PENDING;
    purgeRequestedAt = now;
    purgeDueAt = policy.dueAt(now);
    purgeCausationEventId = causationEventId;
    purgeCorrelationId = correlationId;
    return true;
  }

  /** {@code PURGE_PENDING → PURGED}: email and mobile erased (INV-BC01-17, U21). */
  public Result<Void> completePurge(Instant now) {
    if (status != AccountStatus.PURGE_PENDING) {
      return Result.failure(IdentityAccessErrors.invalidTransition());
    }
    status = AccountStatus.PURGED;
    email = null;
    mobile = null;
    purgedAt = now;
    return Result.success();
  }

  // ------------------------------------------------------------------ roles, flags

  /**
   * Adds a role (the caller checked {@code RoleAssignmentPolicy}).
   *
   * @return {@code true} if it was not held before
   */
  public boolean grantRole(Role role) {
    return roles.add(Objects.requireNonNull(role, "role"));
  }

  /**
   * Removes a role.
   *
   * @return {@code true} if it was held
   */
  public boolean revokeRole(Role role) {
    return roles.remove(role);
  }

  public void markEmailVerified() {
    emailVerified = true;
  }

  public void enableMfa() {
    mfaEnabled = true;
  }

  // ------------------------------------------------------------------ accessors

  public AccountType accountType() {
    return accountType;
  }

  /** The email; {@code null} after purge. */
  public EmailAddress email() {
    return email;
  }

  /** The mobile; {@code null} after purge. */
  public MobileNumber mobile() {
    return mobile;
  }

  public Language preferredLanguage() {
    return preferredLanguage;
  }

  public AccountStatus status() {
    return status;
  }

  public boolean emailVerified() {
    return emailVerified;
  }

  public boolean mobileVerified() {
    return mobileVerified;
  }

  public boolean mfaEnabled() {
    return mfaEnabled;
  }

  public int failedLoginCount() {
    return failedLoginCount;
  }

  public Instant lockedUntil() {
    return lockedUntil;
  }

  /** Unmodifiable copy of the roles. */
  public Set<Role> roles() {
    return Set.copyOf(roles);
  }

  public Instant purgeRequestedAt() {
    return purgeRequestedAt;
  }

  public Instant purgeDueAt() {
    return purgeDueAt;
  }

  public UUID purgeCausationEventId() {
    return purgeCausationEventId;
  }

  public UUID purgeCorrelationId() {
    return purgeCorrelationId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant activatedAt() {
    return activatedAt;
  }

  public Instant purgedAt() {
    return purgedAt;
  }

  @Override
  public String toString() {
    return "UserAccount[" + id() + ", " + accountType + ", " + status + "]";
  }

  /** Rehydration builder (persistence) and the factory's construction path. */
  public static final class Builder {
    private UserAccountId id;
    private long version;
    private AccountType accountType;
    private EmailAddress email;
    private MobileNumber mobile;
    private Language preferredLanguage;
    private AccountStatus status;
    private boolean emailVerified;
    private boolean mobileVerified;
    private boolean mfaEnabled;
    private int failedLoginCount;
    private Instant lockedUntil;
    private Set<Role> roles;
    private Instant purgeRequestedAt;
    private Instant purgeDueAt;
    private UUID purgeCausationEventId;
    private UUID purgeCorrelationId;
    private Instant createdAt;
    private Instant activatedAt;
    private Instant purgedAt;

    private Builder() {}

    public Builder id(UserAccountId v) {
      id = v;
      return this;
    }

    public Builder version(long v) {
      version = v;
      return this;
    }

    public Builder accountType(AccountType v) {
      accountType = v;
      return this;
    }

    public Builder email(EmailAddress v) {
      email = v;
      return this;
    }

    public Builder mobile(MobileNumber v) {
      mobile = v;
      return this;
    }

    public Builder preferredLanguage(Language v) {
      preferredLanguage = v;
      return this;
    }

    public Builder status(AccountStatus v) {
      status = v;
      return this;
    }

    public Builder emailVerified(boolean v) {
      emailVerified = v;
      return this;
    }

    public Builder mobileVerified(boolean v) {
      mobileVerified = v;
      return this;
    }

    public Builder mfaEnabled(boolean v) {
      mfaEnabled = v;
      return this;
    }

    public Builder failedLoginCount(int v) {
      failedLoginCount = v;
      return this;
    }

    public Builder lockedUntil(Instant v) {
      lockedUntil = v;
      return this;
    }

    public Builder roles(Set<Role> v) {
      roles = v;
      return this;
    }

    public Builder purgeRequestedAt(Instant v) {
      purgeRequestedAt = v;
      return this;
    }

    public Builder purgeDueAt(Instant v) {
      purgeDueAt = v;
      return this;
    }

    public Builder purgeCausationEventId(UUID v) {
      purgeCausationEventId = v;
      return this;
    }

    public Builder purgeCorrelationId(UUID v) {
      purgeCorrelationId = v;
      return this;
    }

    public Builder createdAt(Instant v) {
      createdAt = v;
      return this;
    }

    public Builder activatedAt(Instant v) {
      activatedAt = v;
      return this;
    }

    public Builder purgedAt(Instant v) {
      purgedAt = v;
      return this;
    }

    public UserAccount build() {
      return new UserAccount(this);
    }
  }
}
