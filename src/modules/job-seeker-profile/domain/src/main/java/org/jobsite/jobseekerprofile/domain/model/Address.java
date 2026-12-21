package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Location;

/** A location with an optional street line. */
public record Address(Location location, String line) {

  public Address {
    Objects.requireNonNull(location, "location");
  }
}
