package org.jobsite.buildingblocks.sharedkernel;

import java.math.BigDecimal;
import java.util.Currency;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * A salary range (K-16): either bound may be empty; present bounds are at least 0 and, if both are
 * present, {@code min <= max}. A missing currency means {@code ILS}. Equality is record equality,
 * so it depends on the {@code BigDecimal} scale ({@code 100} differs from {@code 100.00}):
 * normalize amounts before comparing (review arch N5).
 *
 * @param min lower bound or {@code null}
 * @param max upper bound or {@code null}
 * @param currency currency; {@code null} becomes {@code ILS}
 */
public record SalaryRange(BigDecimal min, BigDecimal max, Currency currency)
    implements ValueObject {

  /** The default currency. */
  public static final Currency DEFAULT_CURRENCY = Currency.getInstance("ILS");

  /** Rejects invalid bounds with {@link IllegalArgumentException}; defaults the currency. */
  public SalaryRange {
    if (!valid(min, max)) {
      throw new IllegalArgumentException("invalid salary range " + min + ".." + max);
    }
    currency = currency == null ? DEFAULT_CURRENCY : currency;
  }

  /** Validates; failure {@code COMMON_INVALID_SALARY_RANGE}. */
  public static Result<SalaryRange> of(BigDecimal min, BigDecimal max, Currency currency) {
    if (!valid(min, max)) {
      return Result.failure(
          Error.validation(
              CommonErrors.INVALID_SALARY_RANGE,
              "Salary bounds must not be negative and the minimum must not exceed the maximum."));
    }
    return Result.success(new SalaryRange(min, max, currency));
  }

  private static boolean valid(BigDecimal min, BigDecimal max) {
    if (min != null && min.signum() < 0) {
      return false;
    }
    if (max != null && max.signum() < 0) {
      return false;
    }
    return min == null || max == null || min.compareTo(max) <= 0;
  }
}
