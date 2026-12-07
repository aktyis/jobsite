package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a {@link ProposedChange}.
 *
 * @param value the UUID
 */
public record ProposedChangeId(UUID value) implements TypedId {

  public ProposedChangeId {
    Objects.requireNonNull(value, "value");
  }

  public static ProposedChangeId newId(IdGenerator ids) {
    return new ProposedChangeId(ids.newUuid());
  }

  public static Result<ProposedChangeId> of(String value) {
    try {
      return Result.success(new ProposedChangeId(UUID.fromString(value)));
    } catch (IllegalArgumentException | NullPointerException e) {
      return Result.failure(Error.validation("COMMON_INVALID_ID", "Not a valid proposal id."));
    }
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
