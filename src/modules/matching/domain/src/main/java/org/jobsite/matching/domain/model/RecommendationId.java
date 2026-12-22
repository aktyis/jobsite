package org.jobsite.matching.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Identifier;

/** Identity of a recommendation. */
public record RecommendationId(UUID value) implements Identifier {

  public RecommendationId {
    Objects.requireNonNull(value, "value");
  }
}
