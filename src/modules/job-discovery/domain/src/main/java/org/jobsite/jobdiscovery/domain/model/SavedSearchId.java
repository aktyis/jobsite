package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.TypedId;

/** Identity of a saved search (local type, package 5.3). */
public record SavedSearchId(UUID value) implements TypedId {

  public SavedSearchId {
    Objects.requireNonNull(value, "value");
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
