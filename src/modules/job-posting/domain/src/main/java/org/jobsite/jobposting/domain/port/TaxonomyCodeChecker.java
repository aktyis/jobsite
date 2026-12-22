package org.jobsite.jobposting.domain.port;

import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Port over BC-02 (XR-47): active codes and reference items. Adapter failures propagate. */
public interface TaxonomyCodeChecker {

  /** The given skill codes that are retired or unknown. */
  Set<String> inactiveSkillCodes(Set<SkillCode> codes);

  boolean isActiveOccupation(OccupationCode code);

  boolean isValidReferenceCode(ReferenceKind kind, String code);

  /** The item order of an active reference item (education rank, Q-BC07-P09). */
  Optional<Integer> referenceRank(ReferenceKind kind, String code);

  /** The {@code region} attribute of a governorate (G-XQ-24). */
  Optional<String> regionOf(String governorateCode);
}
