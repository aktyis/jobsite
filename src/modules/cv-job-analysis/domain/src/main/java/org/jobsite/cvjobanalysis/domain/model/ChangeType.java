package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: ChangeType. */
public enum ChangeType implements ValueObject {
  ADDED,
  RENAMED,
  RETIRED,
  SYNONYM_CHANGED
}
