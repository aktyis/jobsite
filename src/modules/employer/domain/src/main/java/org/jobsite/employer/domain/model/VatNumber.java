package org.jobsite.employer.domain.model;

import java.util.Locale;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** VAT number. Trimmed, upper-cased, {@code ^[A-Za-z0-9-]{3,32}$} (BC05-Q07). */
public record VatNumber(String value) implements ValueObject {

  public VatNumber {
    Objects.requireNonNull(value, "value");
  }

  /** Normalises and validates {@code raw}. */
  public static Result<VatNumber> of(String raw) {
    String v = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    return CompanyIdentity.FORMAT.matcher(v).matches()
        ? Result.success(new VatNumber(v))
        : Result.failure(EmployerErrors.invalidVatNumber());
  }

  /** As {@link #of}, but {@code null} or blank input means "not given". */
  public static Result<VatNumber> optional(String raw) {
    return raw == null || raw.isBlank() ? Result.success(null) : of(raw);
  }
}
