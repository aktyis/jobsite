package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * An item kept out of a profile and reported (INV-BC09-10). The value is a code or free text and is
 * stored in this module only, never in events or views.
 */
public record ExcludedProfileItem(ProfileItemType type, String value, ExclusionReason reason)
    implements ValueObject {

  public ExcludedProfileItem {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(reason, "reason");
  }
}
