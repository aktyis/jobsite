package org.jobsite.taxonomy.domain.port;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** The synonyms of ACTIVE skills (INV-BC02-03; used by {@code SynonymUniquenessChecker}). */
public interface SynonymIndex {

  /** ACTIVE skills owning a synonym with this language and normalized term. */
  Set<SkillCode> activeOwners(Language language, String normalizedTerm);
}
