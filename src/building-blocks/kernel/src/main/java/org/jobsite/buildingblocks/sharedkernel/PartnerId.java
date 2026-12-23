package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of an integration partner (BC-08).
 *
 * <p>K-10: the value is never {@code null}; opaque (never parsed for meaning); {@link #toString()}
 * is the UUID string; on the wire a plain UUID string (G-XQ-44).
 *
 * @param value the UUID
 */
public record PartnerId(UUID value) implements TypedId {

  /** Rejects a {@code null} value with {@link NullPointerException}. */
  public PartnerId {
    Objects.requireNonNull(value, "value");
  }

  /** A new id from the generator. */
  public static PartnerId newId(IdGenerator ids) {
    return new PartnerId(TypedIds.next(ids));
  }

  /** Parses a UUID string; failure {@code COMMON_INVALID_ID} otherwise. */
  public static Result<PartnerId> of(String value) {
    return TypedIds.parse(value, "PartnerId", PartnerId::new);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
