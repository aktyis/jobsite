package org.jobsite.taxonomy.domain.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ReferenceItem;
import org.jobsite.taxonomy.domain.model.ReferenceItemRef;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.port.ItemLookup;
import org.jobsite.taxonomy.domain.port.OccupationGraph;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/**
 * The post-release state while a release is applied: working copies of the loaded aggregates (the
 * repositories' instances are never mutated, so a rejected release leaves no trace) over the
 * published state. Also the {@link OccupationGraph} and {@link ItemLookup} of the re-checks.
 */
final class WorkingState implements OccupationGraph, ItemLookup {

  private final SkillRepository skillRepository;
  private final OccupationRepository occupationRepository;
  private final TrainingProgramRepository trainingProgramRepository;
  private final ReferenceListRepository referenceListRepository;

  private final Map<String, Optional<Skill>> skills = new HashMap<>();
  private final Map<String, Optional<Occupation>> occupations = new HashMap<>();
  private final Map<String, Optional<TrainingProgram>> programs = new HashMap<>();
  private final Map<ReferenceListKey, ReferenceList> lists = new LinkedHashMap<>();

  private final Set<String> freeingSkills = new LinkedHashSet<>();
  private final Set<String> changedSkills = new LinkedHashSet<>();
  private final Set<String> changedOccupations = new LinkedHashSet<>();
  private final Set<String> changedPrograms = new LinkedHashSet<>();
  private final Set<ReferenceListKey> changedLists = new LinkedHashSet<>();

  WorkingState(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository programs,
      ReferenceListRepository lists) {
    this.skillRepository = skills;
    this.occupationRepository = occupations;
    this.trainingProgramRepository = programs;
    this.referenceListRepository = lists;
  }

  Optional<Skill> skill(SkillCode code) {
    return skills.computeIfAbsent(
        code.value(), c -> skillRepository.findByCode(code).map(Skill::copy));
  }

  Optional<Occupation> occupation(OccupationCode code) {
    return occupations.computeIfAbsent(
        code.value(), c -> occupationRepository.findByCode(code).map(Occupation::copy));
  }

  Optional<TrainingProgram> program(TrainingProgramCode code) {
    return programs.computeIfAbsent(
        code.value(), c -> trainingProgramRepository.findByCode(code).map(TrainingProgram::copy));
  }

  ReferenceList list(ReferenceListKey key) {
    return lists.computeIfAbsent(
        key,
        k ->
            referenceListRepository
                .findByKey(k)
                .map(ReferenceList::copy)
                .orElseGet(() -> ReferenceList.empty(k)));
  }

  void put(Skill skill) {
    skills.put(skill.code().value(), Optional.of(skill));
    changedSkills.add(skill.code().value());
  }

  void put(Occupation occupation) {
    occupations.put(occupation.code().value(), Optional.of(occupation));
    changedOccupations.add(occupation.code().value());
  }

  void put(TrainingProgram program) {
    programs.put(program.code().value(), Optional.of(program));
    changedPrograms.add(program.code().value());
  }

  void changedSkill(Skill skill, boolean freesSynonyms) {
    changedSkills.add(skill.code().value());
    if (freesSynonyms) {
      freeingSkills.add(skill.code().value());
    }
  }

  void changedOccupation(Occupation occupation) {
    changedOccupations.add(occupation.code().value());
  }

  void changedProgram(TrainingProgram program) {
    changedPrograms.add(program.code().value());
  }

  void changedList(ReferenceListKey key) {
    changedLists.add(key);
  }

  boolean holdsSkill(SkillCode code) {
    return skills.containsKey(code.value()) && skills.get(code.value()).isPresent();
  }

  /** The changed skills, those that free synonyms first. */
  List<Skill> changedSkills() {
    List<Skill> out = new ArrayList<>();
    for (String code : freeingSkills) {
      out.add(skills.get(code).orElseThrow());
    }
    for (String code : changedSkills) {
      if (!freeingSkills.contains(code)) {
        out.add(skills.get(code).orElseThrow());
      }
    }
    return out;
  }

  List<Occupation> changedOccupations() {
    return changedOccupations.stream().map(c -> occupations.get(c).orElseThrow()).toList();
  }

  List<TrainingProgram> changedPrograms() {
    return changedPrograms.stream().map(c -> programs.get(c).orElseThrow()).toList();
  }

  List<ReferenceList> changedLists() {
    return changedLists.stream().map(lists::get).toList();
  }

  // ------------------------------------------------------------------ OccupationGraph, ItemLookup

  @Override
  public boolean exists(OccupationCode code) {
    return occupation(code).isPresent();
  }

  @Override
  public Optional<OccupationCode> parentOf(OccupationCode code) {
    return occupation(code).map(Occupation::parent);
  }

  @Override
  public Optional<TaxonomyItemStatus> statusOf(TaxonomyItemType type, String code) {
    return switch (type) {
      case SKILL ->
          PublishedLookup.present(ItemCodes.skill(code))
              .flatMap(this::skill)
              .map(CatalogItem::status);
      case OCCUPATION ->
          PublishedLookup.present(ItemCodes.occupation(code))
              .flatMap(this::occupation)
              .map(CatalogItem::status);
      case TRAINING_PROGRAM ->
          PublishedLookup.present(ItemCodes.trainingProgram(code))
              .flatMap(this::program)
              .map(CatalogItem::status);
      case REFERENCE_ITEM ->
          ReferenceItemRef.parse(code)
              .flatMap(ref -> list(ref.key()).item(ref.code()))
              .map(ReferenceItem::status);
    };
  }
}
