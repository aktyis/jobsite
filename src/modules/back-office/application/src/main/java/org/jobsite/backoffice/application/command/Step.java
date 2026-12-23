package org.jobsite.backoffice.application.command;

import java.util.Objects;
import java.util.function.Supplier;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * One owner call and how it is audited. {@code followUpTarget} is set for identity-access
 * disable/enable steps: when such a step is rejected as UNAVAILABLE it is stored for retry.
 */
public record Step<T>(
    AdminAction action,
    AuditTargetType targetType,
    String targetId,
    String reason,
    String before,
    String after,
    Supplier<Result<T>> owner,
    UserAccountId followUpTarget,
    String followUpReasonCode) {

  public Step {
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(targetType, "targetType");
    Objects.requireNonNull(targetId, "targetId");
    Objects.requireNonNull(owner, "owner");
  }

  /** A step audited with an optional reason and no before/after. */
  public static <T> Step<T> of(
      AdminAction action,
      AuditTargetType type,
      String targetId,
      String reason,
      Supplier<Result<T>> owner) {
    return new Step<>(action, type, targetId, reason, null, null, owner, null, null);
  }

  /** An identity-access disable/enable step that is retried automatically when UNAVAILABLE. */
  public static Step<Void> followUp(
      AdminAction action, UserAccountId target, String reasonCode, Supplier<Result<Void>> owner) {
    return new Step<>(
        action,
        AuditTargetType.USER_ACCOUNT,
        target.value().toString(),
        null,
        null,
        null,
        owner,
        target,
        reasonCode);
  }
}
