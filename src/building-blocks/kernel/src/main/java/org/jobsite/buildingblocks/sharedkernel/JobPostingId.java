package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a job posting (BC-07).
 *
 * <p>K-10: the value is never {@code null}; opaque (never parsed for meaning); {@link #toString()}
 * is the UUID string; on the wire a plain UUID string (G-XQ-44).
 *
 * @param value the UUID
 */
public record JobPostingId(UUID value) implements TypedId {

  /** Rejects a {@code null} value with {@link NullPointerException}. */
  public JobPostingId {
    Objects.requireNonNull(value, "value");
  }

  /** A new id from the generator. */
  public static JobPostingId newId(IdGenerator ids) {
    return new JobPostingId(TypedIds.next(ids));
  }

  /** Parses a UUID string; failure {@code COMMON_INVALID_ID} otherwise. */
  public static Result<JobPostingId> of(String value) {
    return TypedIds.parse(value, "JobPostingId", JobPostingId::new);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
