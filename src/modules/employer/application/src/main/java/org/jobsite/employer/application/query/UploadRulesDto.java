package org.jobsite.employer.application.query;

import java.util.List;

/** The BC-03 upload rules (G-XQ-21) plus the image limit. */
public record UploadRulesDto(Rule logo, Rule image, Rule document, int maxImages) {

  /** Allowed content types and maximum size of one purpose. */
  public record Rule(List<String> allowedTypes, long maxBytes) {}
}
