package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** One change of a taxonomy release (BC-02 #36 shape without REFERENCE_ITEM). */
public record TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType)
    implements ValueObject {

  public TaxonomyChange {
    Objects.requireNonNull(itemType, "itemType");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(changeType, "changeType");
  }
}
