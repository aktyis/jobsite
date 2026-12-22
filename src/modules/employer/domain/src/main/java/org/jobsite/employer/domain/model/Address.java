package org.jobsite.employer.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * Postal location of a company (governorate, locality, street line). Each part is trimmed on
 * construction, so the length that {@link FieldLimits} checks is the length that is stored (review
 * R1).
 */
public record Address(String governorate, String locality, String line) implements ValueObject {

  public Address {
    governorate = trim(governorate);
    locality = trim(locality);
    line = trim(line);
  }

  private static String trim(String value) {
    return value == null ? null : value.trim();
  }
}
