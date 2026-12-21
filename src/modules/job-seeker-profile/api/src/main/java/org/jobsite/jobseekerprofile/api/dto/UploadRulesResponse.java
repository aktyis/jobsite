package org.jobsite.jobseekerprofile.api.dto;

import java.util.List;

/** The BC-03 upload rules of the two seeker upload purposes. */
public record UploadRulesResponse(Rule resume, Rule supplementary) {

  /** Allowed content types and the size limit. */
  public record Rule(List<String> allowedTypes, long maxBytes) {}
}
