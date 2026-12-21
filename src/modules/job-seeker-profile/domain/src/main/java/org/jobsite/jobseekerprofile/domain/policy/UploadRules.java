package org.jobsite.jobseekerprofile.domain.policy;

import java.util.List;

/** Upload limits of one document purpose, as BC-03 reports them (G-XQ-21). */
public record UploadRules(List<String> allowedContentTypes, long maxBytes) {

  public UploadRules {
    allowedContentTypes = List.copyOf(allowedContentTypes);
  }

  /** Whether the content type is allowed (case-insensitive, parameters ignored). */
  public boolean allows(String contentType) {
    if (contentType == null) {
      return false;
    }
    String base = contentType.split(";", 2)[0].strip();
    return allowedContentTypes.stream().anyMatch(t -> t.equalsIgnoreCase(base));
  }

  /** Whether the size is within the limit. */
  public boolean fits(long sizeBytes) {
    return sizeBytes >= 0 && sizeBytes <= maxBytes;
  }
}
