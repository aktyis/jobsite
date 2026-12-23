package org.jobsite.taxonomy.domain.service;

import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;

/**
 * INV-BC02-15 (BC-02 §7): attributes must be declared by the list and every declared attribute
 * present with an allowed value ({@code GOVERNORATE.region ∈ {WEST_BANK, GAZA}}); otherwise {@code
 * TAXONOMY_ATTRIBUTE_INVALID}. The rule lives with the list metadata ({@link
 * ReferenceListKey#checkAttributes}).
 */
public final class ReferenceAttributeSpecification {

  public Result<Void> isSatisfiedBy(ReferenceListKey key, Map<String, String> attributes) {
    return key.checkAttributes(attributes);
  }
}
