package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of an employer (BC-05). Separate from user accounts: linked to them only through {@code
 * EmployerMembership} (Foundations §8.3), so there is no {@code forUserAccount}.
 *
 * <p>K-10: the value is never {@code null}; opaque (never parsed for meaning); {@link #toString()}
 * is the UUID string; on the wire a plain UUID string (G-XQ-44).
 *
 * @param value the UUID
 */
public record EmployerId(UUID value) implements TypedId {

  /** Rejects a {@code null} value with {@link NullPointerException}. */
  public EmployerId {
    Objects.requireNonNull(value, "value");
  }

  /** A new id from the generator. */
  public static EmployerId newId(IdGenerator ids) {
    return new EmployerId(TypedIds.next(ids));
  }

  /** Parses a UUID string; failure {@code COMMON_INVALID_ID} otherwise. */
  public static Result<EmployerId> of(String value) {
    return TypedIds.parse(value, "EmployerId", EmployerId::new);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
