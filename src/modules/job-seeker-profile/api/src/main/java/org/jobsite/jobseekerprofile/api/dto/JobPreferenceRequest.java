package org.jobsite.jobseekerprofile.api.dto;

import java.math.BigDecimal;
import java.util.List;

/** Body of {@code PUT /job-seekers/me/preferences}; the answer echoes it. */
public record JobPreferenceRequest(
    List<String> jobTypes,
    List<String> industryCodes,
    List<LocationBody> locations,
    SalaryRangeBody salaryRange,
    List<String> workArrangements) {

  /** A governorate, optionally narrowed to a locality. */
  public record LocationBody(String governorate, String locality) {}

  /** A salary range. */
  public record SalaryRangeBody(BigDecimal min, BigDecimal max, String currency) {}
}
