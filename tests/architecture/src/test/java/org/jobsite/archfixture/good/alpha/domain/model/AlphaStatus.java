package org.jobsite.archfixture.good.alpha.domain.model;

import org.jobsite.archfixture.kernel.domain.ValueObject;

public enum AlphaStatus implements ValueObject {
  ACTIVE {
    @Override
    public boolean isOpen() {
      return true;
    }
  },
  CLOSED;

  public boolean isOpen() {
    return false;
  }
}
