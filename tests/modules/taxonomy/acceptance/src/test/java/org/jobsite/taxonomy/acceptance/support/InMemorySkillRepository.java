package org.jobsite.taxonomy.acceptance.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.service.TermNormalizer;

/**
 * Fake {@link SkillRepository} (Foundations §10.3): a map by code. Matching uses the production
 * {@link TermNormalizer}; search is "normalized query contained in the label or a synonym of the
 * query language", ordered by code. The real (trigram) search is pinned by the integration tests.
 */
public final class InMemorySkillRepository implements SkillRepository {

  private static final TermNormalizer NORMALIZER = new TermNormalizer();

  private final Map<String, Skill> byCode = new LinkedHashMap<>();

  @Override
  public synchronized Optional<Skill> findByCode(SkillCode code) {
    return Optional.ofNullable(byCode.get(code.value()));
  }

  @Override
  public synchronized List<Skill> findByCodes(Collection<SkillCode> codes) {
    List<Skill> found = new ArrayList<>();
    for (SkillCode code : codes) {
      Skill skill = byCode.get(code.value());
      if (skill != null) {
        found.add(skill);
      }
    }
    return found;
  }

  @Override
  public synchronized List<Skill> findActiveByNormalizedTerm(
      Language language, String normalizedTerm) {
    return sorted(
        byCode.values().stream()
            .filter(s -> s.status() == TaxonomyItemStatus.ACTIVE)
            .filter(s ->
                NORMALIZER.normalize(s.label().in(language), language).equals(normalizedTerm)
                    || s.synonyms().stream()
                        .anyMatch(t ->
                            t.language() == language && t.normalizedTerm().equals(normalizedTerm)))
            .toList());
  }

  @Override
  public synchronized List<Skill> search(
      String normalizedQuery,
      Language language,
      int limit,
      boolean includeRetired,
      SkillType skillType) {
    String q = NORMALIZER.normalize(normalizedQuery, language);
    return sorted(
            byCode.values().stream()
                .filter(s -> includeRetired || s.status() == TaxonomyItemStatus.ACTIVE)
                .filter(s -> skillType == null || s.skillType() == skillType)
                .filter(s -> matches(s, q, language))
                .toList())
        .stream()
        .limit(limit)
        .toList();
  }

  @Override
  public synchronized List<Skill> findAll() {
    return sorted(List.copyOf(byCode.values()));
  }

  @Override
  public synchronized void save(Skill skill) {
    byCode.put(skill.code().value(), skill);
  }

  private static boolean matches(Skill skill, String q, Language language) {
    if (NORMALIZER.normalize(skill.label().in(language), language).contains(q)) {
      return true;
    }
    for (LocalizedTerm term : skill.synonyms()) {
      if (term.language() == language && term.normalizedTerm().contains(q)) {
        return true;
      }
    }
    return false;
  }

  private static List<Skill> sorted(List<Skill> skills) {
    return skills.stream().sorted(Comparator.comparing(s -> s.code().value())).toList();
  }
}
