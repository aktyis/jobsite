package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The seeker side of a calculation: the overlaid profile and its versions. No gender. */
public record ScoringInput(
    SeekerMatchingProfile profile, int profileVersion, int preferenceRevision)
    implements ValueObject {

  public ScoringInput {
    Objects.requireNonNull(profile, "profile");
  }
}
