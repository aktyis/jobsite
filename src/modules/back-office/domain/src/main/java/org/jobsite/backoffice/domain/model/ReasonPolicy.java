package org.jobsite.backoffice.domain.model;

import org.jobsite.buildingblocks.domain.Result;

/**
 * The reason rule of INV-BC14-07: trimmed, 1 to 1000 characters. In {@code model} because {@link
 * ModerationCase} uses it (R13).
 */
public final class ReasonPolicy {

  public static final int MAX_LENGTH = 1000;

  private ReasonPolicy() {}

  /** The trimmed reason, or {@code REASON_REQUIRED} / {@code REASON_TOO_LONG}. */
  public static Result<String> requireReason(String reason) {
    String trimmed = reason == null ? "" : reason.strip();
    if (trimmed.isEmpty()) {
      return Result.failure(BackOfficeErrors.reasonRequired());
    }
    if (trimmed.length() > MAX_LENGTH) {
      return Result.failure(BackOfficeErrors.reasonTooLong());
    }
    return Result.success(trimmed);
  }
}
