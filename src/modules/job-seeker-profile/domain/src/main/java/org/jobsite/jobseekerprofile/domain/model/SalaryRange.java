package org.jobsite.jobseekerprofile.domain.model;

import java.math.BigDecimal;
import java.util.Currency;

/**
 * Expected salary range; not self-validating so the use case can answer {@code _INVALID_SALARY}.
 */
public record SalaryRange(BigDecimal min, BigDecimal max, Currency currency) {

  /** min ≤ max, no negative amount, a currency when an amount is given (U30). */
  public boolean isValid() {
    if ((min != null && min.signum() < 0) || (max != null && max.signum() < 0)) {
      return false;
    }
    if ((min != null || max != null) && currency == null) {
      return false;
    }
    return min == null || max == null || min.compareTo(max) <= 0;
  }
}
