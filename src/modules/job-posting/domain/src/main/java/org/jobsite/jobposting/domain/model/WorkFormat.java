package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;

/** Arrangement and location; the location is empty for ONLINE (INV-BC07-12). */
public record WorkFormat(WorkArrangement arrangement, Location location) {
  public WorkFormat {
    Objects.requireNonNull(arrangement, "arrangement");
  }
}
