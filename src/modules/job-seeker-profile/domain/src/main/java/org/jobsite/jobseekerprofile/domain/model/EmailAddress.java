package org.jobsite.jobseekerprofile.domain.model;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;

/** Email address, lower-cased, at most 254 chars (package §5.1). */
public record EmailAddress(String value) {

  private static final Pattern FORMAT =
      Pattern.compile("^[A-Za-z0-9._%+'-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$");

  public EmailAddress {
    Objects.requireNonNull(value, "value");
  }

  /** Validates and normalises the input; {@code _INVALID_EMAIL} otherwise. */
  public static Result<EmailAddress> of(String input) {
    if (input == null) {
      return Result.failure(JobSeekerProfileErrors.invalidEmail());
    }
    String v = input.strip().toLowerCase(Locale.ROOT);
    if (v.length() > 254 || !FORMAT.matcher(v).matches()) {
      return Result.failure(JobSeekerProfileErrors.invalidEmail());
    }
    return Result.success(new EmailAddress(v));
  }

  @Override
  public String toString() {
    return "EmailAddress[***]";
  }
}
