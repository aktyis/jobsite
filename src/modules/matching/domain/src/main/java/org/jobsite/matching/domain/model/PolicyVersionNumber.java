package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.domain.Identifier;

/** Number of a policy version, starting at 1. */
public record PolicyVersionNumber(int value) implements Identifier {

  public PolicyVersionNumber {
    if (value < 1) {
      throw new IllegalArgumentException("policy version must be >= 1, was " + value);
    }
  }

  public PolicyVersionNumber next() {
    return new PolicyVersionNumber(value + 1);
  }
}
