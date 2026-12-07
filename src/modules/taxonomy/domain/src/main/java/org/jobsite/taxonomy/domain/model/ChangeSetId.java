package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.TypedId;

/**
 * Identity of a {@link TaxonomyChangeSet}.
 *
 * @param value the UUID
 */
public record ChangeSetId(UUID value) implements TypedId {

  public ChangeSetId {
    Objects.requireNonNull(value, "value");
  }

  public static ChangeSetId newId(IdGenerator ids) {
    return new ChangeSetId(ids.newUuid());
  }

  public static Result<ChangeSetId> of(String value) {
    try {
      return Result.success(new ChangeSetId(UUID.fromString(value)));
    } catch (IllegalArgumentException | NullPointerException e) {
      return Result.failure(Error.validation("COMMON_INVALID_ID", "Not a valid change set id."));
    }
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
