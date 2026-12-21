package org.jobsite.employer.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Mobile number in E.164 (G-XQ-25). */
public record MobileNumber(String value) implements ValueObject {

  private static final Pattern E164 = Pattern.compile("^\\+[1-9][0-9]{7,14}$");

  public MobileNumber {
    Objects.requireNonNull(value, "value");
  }

  public static Result<MobileNumber> of(String raw) {
    String v = raw == null ? "" : raw.trim();
    return E164.matcher(v).matches()
        ? Result.success(new MobileNumber(v))
        : Result.failure(EmployerErrors.invalidMobile());
  }
}
