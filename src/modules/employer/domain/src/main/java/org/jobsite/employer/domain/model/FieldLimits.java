package org.jobsite.employer.domain.model;

import java.net.URI;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Maximum lengths of free-text fields (package §11 column sizes; review S7). Too long is {@code
 * EMPLOYER_FIELD_INVALID} (400), checked before anything is stored, never a database error.
 */
public final class FieldLimits {

  public static final int NAME = 200;
  public static final int DISPLAY_NAME = 200;
  public static final int DESCRIPTION = 5000;
  public static final int INDUSTRY_CODE = 64;
  public static final int COMPANY_SIZE_CODE = 32;
  public static final int GOVERNORATE = 64;
  public static final int LOCALITY = 128;
  public static final int ADDRESS_LINE = 256;
  public static final int WEBSITE = 2048;
  public static final int STATUS_REASON = 500;
  public static final int DECISION_REASON = 1000;

  private FieldLimits() {}

  /** {@code value} is {@code null} or at most {@code max} characters after trimming. */
  public static Result<Void> check(String field, String value, int max) {
    if (value != null && value.trim().length() > max) {
      return Result.failure(EmployerErrors.fieldInvalid(field));
    }
    return Result.success();
  }

  /** The editable profile fields of Step 2 and a profile update. */
  public static Result<Void> checkProfile(
      String name,
      UserText description,
      String industryCode,
      String companySizeCode,
      Address address,
      URI website) {
    return check("name", name, NAME)
        .flatMap(
            v -> check("description", description == null ? null : description.text(), DESCRIPTION))
        .flatMap(v -> check("industry", industryCode, INDUSTRY_CODE))
        .flatMap(v -> check("companySize", companySizeCode, COMPANY_SIZE_CODE))
        .flatMap(
            v -> check("governorate", address == null ? null : address.governorate(), GOVERNORATE))
        .flatMap(v -> check("locality", address == null ? null : address.locality(), LOCALITY))
        .flatMap(v -> check("addressLine", address == null ? null : address.line(), ADDRESS_LINE))
        .flatMap(v -> check("website", website == null ? null : website.toString(), WEBSITE));
  }
}
