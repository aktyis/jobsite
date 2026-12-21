package org.jobsite.employer.domain.model;

import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Company ID of an employer. Trimmed, upper-cased, {@code ^[A-Za-z0-9-]{3,32}$} (BC05-Q07). */
public record CompanyId(String value) implements ValueObject {

  public CompanyId {
    Objects.requireNonNull(value, "value");
  }

  /** Normalises and validates {@code raw}. */
  public static Result<CompanyId> of(String raw) {
    String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    return CompanyIdentity.FORMAT.matcher(v).matches()
        ? Result.success(new CompanyId(v))
        : Result.failure(EmployerErrors.invalidCompanyId());
  }

  /** As {@link #of}, but {@code null} or blank input means "not given". */
  public static Result<CompanyId> optional(String raw) {
    return raw == null || raw.isBlank() ? Result.success(null) : of(raw);
  }
}
