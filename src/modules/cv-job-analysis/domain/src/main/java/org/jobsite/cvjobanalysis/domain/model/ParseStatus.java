package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: ParseStatus. */
public enum ParseStatus implements ValueObject {
  REQUESTED,
  EXTRACTING,
  PARSED,
  FAILED
}
