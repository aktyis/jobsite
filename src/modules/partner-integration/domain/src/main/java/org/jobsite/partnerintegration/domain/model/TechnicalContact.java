package org.jobsite.partnerintegration.domain.model;

import java.util.regex.Pattern;
import org.jobsite.buildingblocks.domain.Result;

/** Technical contact of the partner. Never part of an event, a log line or a row error. */
public record TechnicalContact(String name, String email, String phone) {

  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+$");
  private static final Pattern E164 = Pattern.compile("^\\+[1-9][0-9]{6,14}$");

  public static Result<TechnicalContact> of(String name, String email, String phone) {
    if (name == null || name.isBlank()) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("contactName", "must not be blank"));
    }
    if (email == null || email.isBlank()) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("contactEmail", "must not be blank"));
    }
    if (!EMAIL.matcher(email.strip()).matches()) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("contactEmail", "is not an e-mail address"));
    }
    String number = phone == null || phone.isBlank() ? null : phone.strip();
    if (number != null && !E164.matcher(number).matches()) {
      return Result.failure(
          PartnerIntegrationErrors.validationFailed("contactPhone", "must be in E.164 format"));
    }
    return Result.success(new TechnicalContact(name.strip(), email.strip(), number));
  }
}
