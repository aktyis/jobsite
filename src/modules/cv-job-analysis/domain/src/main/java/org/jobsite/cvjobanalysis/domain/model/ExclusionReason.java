package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: ExclusionReason. */
public enum ExclusionReason implements ValueObject {
  UNKNOWN_CODE,
  NOT_NORMALIZABLE,
  INVALID_PERIOD
}
