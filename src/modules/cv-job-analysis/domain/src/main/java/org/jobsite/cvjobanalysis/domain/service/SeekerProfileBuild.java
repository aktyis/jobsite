package org.jobsite.cvjobanalysis.domain.service;

import java.util.List;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;

/** The seeker profile and the items kept out of it. */
public record SeekerProfileBuild(SeekerMatchingProfile profile, List<ExcludedProfileItem> excluded)
    implements ValueObject {
  public SeekerProfileBuild {
    excluded = List.copyOf(excluded);
  }
}
