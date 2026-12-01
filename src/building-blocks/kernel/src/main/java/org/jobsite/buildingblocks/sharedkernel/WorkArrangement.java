package org.jobsite.buildingblocks.sharedkernel;

import org.jobsite.buildingblocks.domain.ValueObject;

/** Where the work happens (K-19, closed set). */
public enum WorkArrangement implements ValueObject {
  PHYSICAL,
  ONLINE,
  HYBRID
}
