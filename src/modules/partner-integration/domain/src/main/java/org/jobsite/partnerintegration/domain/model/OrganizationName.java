package org.jobsite.partnerintegration.domain.model;

import org.jobsite.buildingblocks.domain.Result;

/** Name of the partner organisation: non-blank, at most 200 characters. */
public record OrganizationName(String value) {

  public static final int MAX_LENGTH = 200;

  public static Result<OrganizationName> of(String value) {
    if (value == null || value.isBlank()) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("organizationName", "must not be blank"));
    }
    String name = value.strip();
    if (name.length() > MAX_LENGTH) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed(
              "organizationName", "must be at most " + MAX_LENGTH + " characters"));
    }
    return Result.success(new OrganizationName(name));
  }
}
