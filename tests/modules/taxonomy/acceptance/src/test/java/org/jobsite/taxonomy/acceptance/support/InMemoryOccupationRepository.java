package org.jobsite.taxonomy.acceptance.support;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.service.TermNormalizer;

/**
 * Fake {@link OccupationRepository}: a map by code; search as in {@link InMemorySkillRepository}.
 */
public final class InMemoryOccupationRepository implements OccupationRepository {

  private static final TermNormalizer NORMALIZER = new TermNormalizer();

  private final Map<String, Occupation> byCode = new LinkedHashMap<>();

  @Override
  public synchronized Optional<Occupation> findByCode(OccupationCode code) {
    return Optional.ofNullable(byCode.get(code.value()));
  }

  @Override
  public synchronized List<Occupation> findChildren(OccupationCode parent) {
    return sorted(
        byCode.values().stream().filter(o -> Objects.equals(o.parent(), parent)).toList());
  }

  @Override
  public synchronized List<Occupation> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired) {
    String q = NORMALIZER.normalize(normalizedQuery, language);
    return sorted(
            byCode.values().stream()
                .filter(o -> includeRetired || o.status() == TaxonomyItemStatus.ACTIVE)
                .filter(o -> NORMALIZER.normalize(o.label().in(language), language).contains(q))
                .toList())
        .stream()
        .limit(limit)
        .toList();
  }

  @Override
  public synchronized List<Occupation> findAll() {
    return sorted(List.copyOf(byCode.values()));
  }

  @Override
  public synchronized void save(Occupation occupation) {
    byCode.put(occupation.code().value(), occupation);
  }

  private static List<Occupation> sorted(List<Occupation> items) {
    return items.stream().sorted(Comparator.comparing(o -> o.code().value())).toList();
  }
}
