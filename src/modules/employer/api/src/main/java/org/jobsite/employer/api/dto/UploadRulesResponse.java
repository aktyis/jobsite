package org.jobsite.employer.api.dto;

import java.util.List;

/** {@code GET /employers/upload-rules}: the BC-03 values plus the image limit. */
public record UploadRulesResponse(Rule logo, ImageRule image, Rule document) {

  /** Allowed types and size of one purpose. */
  public record Rule(List<String> allowedTypes, long maxBytes) {}

  /** Image rule with the maximum number of images. */
  public record ImageRule(List<String> allowedTypes, long maxBytes, int maxCount) {}
}
