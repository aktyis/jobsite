package org.jobsite.identityaccess.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Palestinian mobile number in E.164 (G-XQ-25): {@code ^\+97[02]5[69]\d{7}$}, else {@code
 * IDENTITY_ACCESS_INVALID_MOBILE}.
 *
 * @param value the number
 */
public record MobileNumber(String value) {

  private static final Pattern FORMAT = Pattern.compile("^\\+97[02]5[69]\\d{7}$");

  public MobileNumber {
    Objects.requireNonNull(value, "value");
  }

  /** Validates the trimmed input. */
  public static Result<MobileNumber> of(String raw) {
    if (raw == null) {
      return Result.failure(IdentityAccessErrors.invalidMobile());
    }
    String trimmed = raw.trim();
    if (!FORMAT.matcher(trimmed).matches()) {
      return Result.failure(IdentityAccessErrors.invalidMobile());
    }
    return Result.success(new MobileNumber(trimmed));
  }
}
