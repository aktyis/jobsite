package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.beans.factory.ObjectProvider;

/** BC-02 {@link TaxonomyReader} as the taxonomy port: only ACTIVE items count. */
public final class TaxonomyAdapter implements TaxonomyPort {

  private final ObjectProvider<TaxonomyReader> upstream;

  public TaxonomyAdapter(ObjectProvider<TaxonomyReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public boolean isActive(SkillCode code) {
    return upstream
        .getObject()
        .findSkill(code)
        .filter(s -> s.status() == TaxonomyItemStatus.ACTIVE)
        .isPresent();
  }

  @Override
  public boolean isValidReferenceCode(ReferenceKind kind, String code) {
    if (kind == ReferenceKind.TRAINING_PROGRAM) {
      return upstream
          .getObject()
          .findTrainingProgram(new TrainingProgramCode(code))
          .filter(t -> t.status() == TaxonomyItemStatus.ACTIVE)
          .isPresent();
    }
    return items(kind).stream().anyMatch(i -> i.code().equals(code));
  }

  @Override
  public Optional<Integer> educationRank(String educationLevelCode) {
    return items(ReferenceKind.EDUCATION_LEVEL).stream()
        .filter(i -> i.code().equals(educationLevelCode))
        .map(ReferenceItemView::order)
        .findFirst();
  }

  @Override
  public List<FilterValue> filterValues(ReferenceKind kind, Language lang) {
    return items(kind).stream()
        .sorted(Comparator.comparingInt(ReferenceItemView::order))
        .map(i -> new FilterValue(i.code(), lang == Language.AR ? i.labelAr() : i.labelEn()))
        .toList();
  }

  @Override
  public List<FilterValue> skillLabels(Collection<String> codes, Language lang) {
    if (codes.isEmpty()) {
      return List.of();
    }
    return upstream.getObject().findSkills(codes.stream().map(SkillCode::new).toList()).stream()
        .filter(s -> s.status() == TaxonomyItemStatus.ACTIVE)
        .map(s -> new FilterValue(s.code().value(), label(s, lang)))
        .toList();
  }

  private static String label(SkillView s, Language lang) {
    return lang == Language.AR ? s.labelAr() : s.labelEn();
  }

  private List<ReferenceItemView> items(ReferenceKind kind) {
    ReferenceListKey key =
        switch (kind) {
          case INDUSTRY -> ReferenceListKey.INDUSTRY;
          case GOVERNORATE -> ReferenceListKey.GOVERNORATE;
          case LOCALITY -> ReferenceListKey.LOCALITY;
          case EDUCATION_LEVEL -> ReferenceListKey.EDUCATION_LEVEL;
          case TRAINING_PROGRAM -> throw new IllegalArgumentException("not a reference list");
        };
    return upstream
        .getObject()
        .referenceList(key, false)
        .map(ReferenceListView::items)
        .orElse(List.of())
        .stream()
        .filter(i -> i.status() == TaxonomyItemStatus.ACTIVE)
        .toList();
  }
}
