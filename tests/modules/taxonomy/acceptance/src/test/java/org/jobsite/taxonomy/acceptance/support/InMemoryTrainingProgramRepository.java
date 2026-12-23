package org.jobsite.taxonomy.acceptance.support;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.domain.service.TermNormalizer;

/**
 * Fake {@link TrainingProgramRepository}: a map by code; search as in {@link
 * InMemorySkillRepository}.
 */
public final class InMemoryTrainingProgramRepository implements TrainingProgramRepository {

  private static final TermNormalizer NORMALIZER = new TermNormalizer();

  private final Map<String, TrainingProgram> byCode = new LinkedHashMap<>();

  @Override
  public synchronized Optional<TrainingProgram> findByCode(TrainingProgramCode code) {
    return Optional.ofNullable(byCode.get(code.value()));
  }

  @Override
  public synchronized List<TrainingProgram> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired) {
    String q = NORMALIZER.normalize(normalizedQuery, language);
    return sorted(
            byCode.values().stream()
                .filter(t -> includeRetired || t.status() == TaxonomyItemStatus.ACTIVE)
                .filter(t -> NORMALIZER.normalize(t.label().in(language), language).contains(q))
                .toList())
        .stream()
        .limit(limit)
        .toList();
  }

  @Override
  public synchronized List<TrainingProgram> findAll() {
    return sorted(List.copyOf(byCode.values()));
  }

  @Override
  public synchronized void save(TrainingProgram program) {
    byCode.put(program.code().value(), program);
  }

  private static List<TrainingProgram> sorted(List<TrainingProgram> items) {
    return items.stream().sorted(Comparator.comparing(t -> t.code().value())).toList();
  }
}
