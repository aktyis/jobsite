package org.jobsite.partnerintegration.domain.model;

import java.net.URI;
import java.util.Objects;

/** Source of an imported job: the partner site name and the backlink (INV-BC08-07). */
public record SourceAttribution(String sourceName, URI backlinkUrl) {
  public SourceAttribution {
    Objects.requireNonNull(sourceName, "sourceName");
    Objects.requireNonNull(backlinkUrl, "backlinkUrl");
  }
}
