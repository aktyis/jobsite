package org.jobsite.backoffice.domain.model;

import java.math.BigDecimal;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;

/** Optional numeric bounds (inclusive) and allowed values of a setting; all parts nullable. */
public record SettingConstraints(BigDecimal min, BigDecimal max, Set<String> allowedValues) {

  public SettingConstraints {
    allowedValues = allowedValues == null ? null : Set.copyOf(allowedValues);
  }

  /** No constraint at all. */
  public static SettingConstraints none() {
    return new SettingConstraints(null, null, null);
  }

  /** Checks a canonical value of the given type; bounds are inclusive. */
  public Result<Void> check(SettingValueType type, String canonical) {
    if (type == SettingValueType.INTEGER || type == SettingValueType.DECIMAL) {
      BigDecimal number = new BigDecimal(canonical);
      if (min != null && number.compareTo(min) < 0) {
        return violation();
      }
      if (max != null && number.compareTo(max) > 0) {
        return violation();
      }
    }
    if (allowedValues != null && !allowedValues.isEmpty() && !allowedValues.contains(canonical)) {
      return violation();
    }
    return Result.success();
  }

  private static Result<Void> violation() {
    return Result.failure(BackOfficeErrors.settingConstraintViolation());
  }
}
