package org.jobsite.jobdiscovery.domain.port;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;

/** BC-02 taxonomy access (cached by the application layer where it matters). */
public interface TaxonomyPort {

  /** True when the skill exists and is ACTIVE. */
  boolean isActive(SkillCode code);

  boolean isValidReferenceCode(ReferenceKind kind, String code);

  /** The rank of an education level (position in the BC-02 list), empty when unknown. */
  Optional<Integer> educationRank(String educationLevelCode);

  List<FilterValue> filterValues(ReferenceKind kind, Language lang);

  /** Labels of the given ACTIVE skills; unknown and retired codes are left out. */
  List<FilterValue> skillLabels(Collection<String> codes, Language lang);
}
