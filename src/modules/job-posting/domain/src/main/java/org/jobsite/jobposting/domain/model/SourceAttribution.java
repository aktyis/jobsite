package org.jobsite.jobposting.domain.model;

import java.net.URI;
import java.util.Objects;

/** Name and backlink of the partner site a posting came from (FR-30, both required). */
public record SourceAttribution(String sourceName, URI backlinkUrl) {
  public SourceAttribution {
    Objects.requireNonNull(sourceName, "sourceName");
    Objects.requireNonNull(backlinkUrl, "backlinkUrl");
    if (sourceName.isBlank()) {
      throw new IllegalArgumentException("sourceName must not be blank");
    }
  }
}
