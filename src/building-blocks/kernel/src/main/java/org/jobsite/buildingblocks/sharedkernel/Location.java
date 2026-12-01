package org.jobsite.buildingblocks.sharedkernel;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * A place by Taxonomy reference-data codes (K-15). Whether the codes exist in the reference list is
 * checked by the owning module, not by the kernel.
 *
 * @param governorateCode governorate code, not blank
 * @param localityCode locality code; optional ({@code null}) and never defaulted
 */
public record Location(String governorateCode, String localityCode) implements ValueObject {

  /**
   * Rejects a missing governorate ({@link NullPointerException}) or a blank one ({@link
   * IllegalArgumentException}).
   */
  public Location {
    Objects.requireNonNull(governorateCode, "governorateCode");
    if (governorateCode.isBlank()) {
      throw new IllegalArgumentException("governorateCode must not be blank");
    }
  }

  /** Governorate required; failure {@code COMMON_INVALID_LOCATION}. */
  public static Result<Location> of(String governorateCode, String localityCode) {
    if (governorateCode == null || governorateCode.isBlank()) {
      return Result.failure(
          Error.validation(CommonErrors.INVALID_LOCATION, "A governorate is required."));
    }
    return Result.success(new Location(governorateCode, localityCode));
  }
}
