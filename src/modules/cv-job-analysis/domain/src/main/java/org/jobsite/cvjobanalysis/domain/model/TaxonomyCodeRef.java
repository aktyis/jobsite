package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** A taxonomy code of one item type (the type is part of the key). */
public record TaxonomyCodeRef(TaxonomyItemType itemType, String code) implements ValueObject {

  public TaxonomyCodeRef {
    Objects.requireNonNull(itemType, "itemType");
    Objects.requireNonNull(code, "code");
  }

  /** {@code itemType:code}. */
  public String key() {
    return itemType + ":" + code;
  }
}
