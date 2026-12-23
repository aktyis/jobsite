package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a job seeker (BC-04). Equal to the seeker's {@link UserAccountId} (K-07, G-XQ-12).
 *
 * <p>K-10: the value is never {@code null}; opaque (never parsed for meaning); {@link #toString()}
 * is the UUID string; on the wire a plain UUID string (G-XQ-44).
 *
 * @param value the UUID
 */
public record JobSeekerId(UUID value) implements TypedId {

  /** Rejects a {@code null} value with {@link NullPointerException}. */
  public JobSeekerId {
    Objects.requireNonNull(value, "value");
  }

  /** A new id from the generator. */
  public static JobSeekerId newId(IdGenerator ids) {
    return new JobSeekerId(TypedIds.next(ids));
  }

  /** Parses a UUID string; failure {@code COMMON_INVALID_ID} otherwise. */
  public static Result<JobSeekerId> of(String value) {
    return TypedIds.parse(value, "JobSeekerId", JobSeekerId::new);
  }

  /**
   * The id of the account holder (identity equality, K-07): same UUID as the user account.
   *
   * @throws NullPointerException if {@code userAccountId} is {@code null}
   */
  public static JobSeekerId forUserAccount(UserAccountId userAccountId) {
    return new JobSeekerId(Objects.requireNonNull(userAccountId, "userAccountId").value());
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
