package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A deferred identity-access step whose first attempt was UNAVAILABLE. */
public record AdminFollowUp(
    UUID id,
    UUID correlationId,
    AdminAction action,
    UserAccountId targetUserAccountId,
    String reasonCode,
    AdminId adminId,
    FollowUpStatus status,
    int attempts,
    Instant nextAttemptAt,
    String lastError,
    Instant createdAt) {

  public AdminFollowUp {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(targetUserAccountId, "targetUserAccountId");
    Objects.requireNonNull(adminId, "adminId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(nextAttemptAt, "nextAttemptAt");
    Objects.requireNonNull(createdAt, "createdAt");
  }

  public AdminFollowUp done() {
    return new AdminFollowUp(
        id,
        correlationId,
        action,
        targetUserAccountId,
        reasonCode,
        adminId,
        FollowUpStatus.DONE,
        attempts + 1,
        nextAttemptAt,
        lastError,
        createdAt);
  }

  /** One more failed attempt with the owner's code (never text). */
  public AdminFollowUp failed(String errorCode, Instant nextAttempt, boolean giveUp) {
    return new AdminFollowUp(
        id,
        correlationId,
        action,
        targetUserAccountId,
        reasonCode,
        adminId,
        giveUp ? FollowUpStatus.GAVE_UP : FollowUpStatus.PENDING,
        attempts + 1,
        giveUp ? nextAttemptAt : nextAttempt,
        errorCode,
        createdAt);
  }
}
