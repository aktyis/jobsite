package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;

/** Palestinian mobile number in E.164 (G-XQ-25). */
public record MobileNumber(String e164) {

  private static final Pattern FORMAT = Pattern.compile("^\\+97[02]5[69]\\d{7}$");

  public MobileNumber {
    Objects.requireNonNull(e164, "e164");
  }

  /** Validates the input; {@code _INVALID_MOBILE} otherwise. */
  public static Result<MobileNumber> of(String input) {
    if (input == null || !FORMAT.matcher(input.strip()).matches()) {
      return Result.failure(JobSeekerProfileErrors.invalidMobile());
    }
    return Result.success(new MobileNumber(input.strip()));
  }

  @Override
  public String toString() {
    return "MobileNumber[***]";
  }
}
