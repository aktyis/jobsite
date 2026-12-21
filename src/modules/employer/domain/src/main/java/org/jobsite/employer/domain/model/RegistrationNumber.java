package org.jobsite.employer.domain.model;

import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Commercial registration number. Trimmed, upper-cased, {@code ^[A-Za-z0-9-]{3,32}$} (BC05-Q07).
 */
public record RegistrationNumber(String value) implements ValueObject {

  public RegistrationNumber {
    Objects.requireNonNull(value, "value");
  }

  /** Normalises and validates {@code raw}. */
  public static Result<RegistrationNumber> of(String raw) {
    String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    return CompanyIdentity.FORMAT.matcher(v).matches()
        ? Result.success(new RegistrationNumber(v))
        : Result.failure(EmployerErrors.invalidRegistrationNumber());
  }

  /** As {@link #of}, but {@code null} or blank input means "not given". */
  public static Result<RegistrationNumber> optional(String raw) {
    return raw == null || raw.isBlank() ? Result.success(null) : of(raw);
  }
}
