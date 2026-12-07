package org.jobsite.identityaccess.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.policy.SessionPolicy;

/** An authenticated period with an idle timeout (package §5.2, INV-BC01-10). */
public final class UserSession extends AggregateRoot<SessionId> {

  private final UserAccountId userAccountId;
  private final Instant createdAt;
  private Instant lastSeenAt;
  private Instant idleExpiresAt;
  private final boolean mfaVerified;
  private Instant endedAt;
  private SessionEndReason endReason;

  /** Rehydration constructor. */
  public UserSession(
      SessionId id,
      long version,
      UserAccountId userAccountId,
      Instant createdAt,
      Instant lastSeenAt,
      Instant idleExpiresAt,
      boolean mfaVerified,
      Instant endedAt,
      SessionEndReason endReason) {
    super(id, version);
    this.userAccountId = Objects.requireNonNull(userAccountId, "userAccountId");
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.lastSeenAt = Objects.requireNonNull(lastSeenAt, "lastSeenAt");
    this.idleExpiresAt = Objects.requireNonNull(idleExpiresAt, "idleExpiresAt");
    this.mfaVerified = mfaVerified;
    this.endedAt = endedAt;
    this.endReason = endReason;
  }

  /** A new session starting at {@code now}. */
  public static UserSession start(
      SessionId id,
      UserAccountId userAccountId,
      boolean mfaVerified,
      SessionPolicy policy,
      Instant now) {
    return new UserSession(
        id, 0, userAccountId, now, now, policy.nextIdleExpiry(now), mfaVerified, null, null);
  }

  /** Idle longer than the timeout at {@code now} (U16). */
  public boolean isIdleExpired(Instant now) {
    return now.isAfter(idleExpiresAt);
  }

  /** Not ended and not idle-expired. */
  public boolean isActive(Instant now) {
    return endedAt == null && !isIdleExpired(now);
  }

  /** Activity or explicit extension: {@code idleExpiresAt = now + idleTimeout}. */
  public void touch(SessionPolicy policy, Instant now) {
    lastSeenAt = now;
    idleExpiresAt = policy.nextIdleExpiry(now);
  }

  /**
   * Ends an open session.
   *
   * @return {@code true} if it was open
   */
  public boolean end(SessionEndReason reason, Instant now) {
    if (endedAt != null) {
      return false;
    }
    endedAt = now;
    endReason = Objects.requireNonNull(reason, "reason");
    return true;
  }

  public UserAccountId userAccountId() {
    return userAccountId;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant lastSeenAt() {
    return lastSeenAt;
  }

  public Instant idleExpiresAt() {
    return idleExpiresAt;
  }

  public boolean mfaVerified() {
    return mfaVerified;
  }

  public Instant endedAt() {
    return endedAt;
  }

  public SessionEndReason endReason() {
    return endReason;
  }

  @Override
  public String toString() {
    return "UserSession[" + id() + "]";
  }
}
