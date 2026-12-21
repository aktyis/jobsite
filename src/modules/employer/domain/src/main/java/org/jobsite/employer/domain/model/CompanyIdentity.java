package org.jobsite.employer.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The registry identity of a company; registration and VAT number are optional. */
public record CompanyIdentity(
    CompanyId companyId, RegistrationNumber registrationNumber, VatNumber vatNumber)
    implements ValueObject {

  static final Pattern FORMAT = Pattern.compile("^[A-Za-z0-9-]{3,32}$");

  public CompanyIdentity {
    Objects.requireNonNull(companyId, "companyId");
  }
}
