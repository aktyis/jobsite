package org.jobsite.taxonomy.domain.service;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.port.SynonymIndex;
import org.jobsite.taxonomy.domain.repository.SkillRepository;

/**
 * {@link SynonymIndex} over the published skills: the ACTIVE skills matching the term, restricted
 * to those that own it as a synonym (a label match alone does not count for INV-BC02-03).
 */
public final class RepositorySynonymIndex implements SynonymIndex {

  private final SkillRepository skills;

  public RepositorySynonymIndex(SkillRepository skills) {
    this.skills = Objects.requireNonNull(skills, "skills");
  }

  @Override
  public Set<SkillCode> activeOwners(Language language, String normalizedTerm) {
    return skills.findActiveByNormalizedTerm(language, normalizedTerm).stream()
        .filter(s -> s.isActive() && s.hasSynonym(language, normalizedTerm))
        .map(CatalogItem::code)
        .collect(Collectors.toUnmodifiableSet());
  }
}
