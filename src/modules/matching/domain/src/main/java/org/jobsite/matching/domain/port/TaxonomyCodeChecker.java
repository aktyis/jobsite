package org.jobsite.matching.domain.port;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Port onto BC-02; an outage is {@code MATCHING_UPSTREAM_UNAVAILABLE}. */
public interface TaxonomyCodeChecker {

  /** The subset of {@code codes} that are ACTIVE skills. */
  Result<Set<SkillCode>> activeSkillCodes(Set<SkillCode> codes);

  /** The education level (with its rank) of a code, empty if unknown. */
  Result<Optional<EducationLevel>> educationLevel(String code);
}
