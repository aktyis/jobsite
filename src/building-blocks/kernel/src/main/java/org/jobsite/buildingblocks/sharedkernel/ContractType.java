package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.ValueObject;

/** Kind of employment contract (K-19, closed set). */
public enum ContractType implements ValueObject {
  FULL_TIME,
  PART_TIME,
  TRAINING,
  PROJECT_BASED
}
