package org.jobsite.taxonomy.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * One change of a release (BC-02 §5.5); for {@code REFERENCE_ITEM} the code is {@code
 * "<listKey>:<code>"}.
 *
 * @param itemType the item type
 * @param code the item code
 * @param changeType the change type
 */
public record ReleaseChange(TaxonomyItemType itemType, String code, ChangeType changeType)
    implements ValueObject {

  public ReleaseChange {
    Objects.requireNonNull(itemType, "itemType");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(changeType, "changeType");
  }
}
