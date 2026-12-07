package org.jobsite.identityaccess.domain.model;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Email address, normalized to lower case (package §5.3): at most 254 characters, exactly one
 * {@code @}, else {@code IDENTITY_ACCESS_INVALID_EMAIL}.
 *
 * @param value the normalized address
 */
public record EmailAddress(String value) {

  private static final Pattern SHAPE = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  public EmailAddress {
    Objects.requireNonNull(value, "value");
  }

  /** Validates and normalizes (trim, lower case). */
  public static Result<EmailAddress> of(String raw) {
    if (raw == null) {
      return Result.failure(IdentityAccessErrors.invalidEmail());
    }
    String normalized = raw.trim().toLowerCase(Locale.ROOT);
    if (normalized.length() > 254 || !SHAPE.matcher(normalized).matches()) {
      return Result.failure(IdentityAccessErrors.invalidEmail());
    }
    return Result.success(new EmailAddress(normalized));
  }
}
