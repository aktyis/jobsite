package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: ReviewState. */
public enum ReviewState implements ValueObject {
  SUGGESTED,
  ACCEPTED,
  CORRECTED,
  REJECTED
}
