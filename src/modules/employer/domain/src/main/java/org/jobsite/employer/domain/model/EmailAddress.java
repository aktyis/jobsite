package org.jobsite.employer.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Contact email of an employer (module-local copy of the BC-04 rules). */
public record EmailAddress(String value) implements ValueObject {

  private static final Pattern FORMAT = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

  public EmailAddress {
    Objects.requireNonNull(value, "value");
  }

  public static Result<EmailAddress> of(String raw) {
    String v = raw == null ? "" : raw.trim();
    return v.length() <= 254 && FORMAT.matcher(v).matches()
        ? Result.success(new EmailAddress(v))
        : Result.failure(EmployerErrors.invalidEmail());
  }
}
