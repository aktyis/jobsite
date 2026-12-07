package org.jobsite.identityaccess.domain.model;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;

/**
 * What the user typed as login name: an email if it contains {@code @}, else a mobile number
 * (package §5.3). Masked in {@code toString()} (no account oracle in logs).
 *
 * @param value the raw text
 */
public record LoginName(String value) {

  /** The email this login name denotes, if it contains {@code @} and is valid. */
  public Optional<EmailAddress> email() {
    if (value == null || value.indexOf('@') < 0) {
      return Optional.empty();
    }
    return valueOf(EmailAddress.of(value));
  }

  /** The mobile this login name denotes, if it has no {@code @} and is valid. */
  public Optional<MobileNumber> mobile() {
    if (value == null || value.indexOf('@') >= 0) {
      return Optional.empty();
    }
    return valueOf(MobileNumber.of(value));
  }

  private static <T> Optional<T> valueOf(Result<T> result) {
    return result.isSuccess() ? Optional.of(result.value()) : Optional.empty();
  }

  @Override
  public String toString() {
    return "LoginName[***]";
  }
}
