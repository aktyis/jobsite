package org.jobsite.taxonomy.domain.service;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.ReferenceItem;
import org.jobsite.taxonomy.domain.model.ReferenceItemRef;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.port.ItemLookup;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/** {@link ItemLookup} over the published state only (the item tables). */
final class PublishedLookup implements ItemLookup {

  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;

  PublishedLookup(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
  }

  @Override
  public Optional<TaxonomyItemStatus> statusOf(TaxonomyItemType type, String code) {
    return switch (type) {
      case SKILL ->
          present(ItemCodes.skill(code)).flatMap(skills::findByCode).map(CatalogItem::status);
      case OCCUPATION ->
          present(ItemCodes.occupation(code))
              .flatMap(occupations::findByCode)
              .map(CatalogItem::status);
      case TRAINING_PROGRAM ->
          present(ItemCodes.trainingProgram(code))
              .flatMap(trainingPrograms::findByCode)
              .map(CatalogItem::status);
      case REFERENCE_ITEM ->
          ReferenceItemRef.parse(code)
              .flatMap(ref -> referenceLists.findByKey(ref.key()).flatMap(l -> l.item(ref.code())))
              .map(ReferenceItem::status);
    };
  }

  static <T> Optional<T> present(Result<T> parsed) {
    return parsed.isSuccess() ? Optional.of(parsed.value()) : Optional.empty();
  }
}
