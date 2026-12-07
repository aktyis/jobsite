package org.jobsite.taxonomy.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TermNormalization;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/** Minimal in-memory repositories for the domain unit tests. */
final class Fakes {

  private Fakes() {}

  static final class Skills implements SkillRepository {
    final Map<String, Skill> byCode = new LinkedHashMap<>();

    @Override
    public Optional<Skill> findByCode(SkillCode code) {
      return Optional.ofNullable(byCode.get(code.value()));
    }

    @Override
    public List<Skill> findByCodes(Collection<SkillCode> codes) {
      return codes.stream().map(c -> byCode.get(c.value())).filter(Objects::nonNull).toList();
    }

    @Override
    public List<Skill> findActiveByNormalizedTerm(Language language, String normalizedTerm) {
      return byCode.values().stream()
          .filter(Skill::isActive)
          .filter(s ->
              TermNormalization.normalize(s.label().in(language), language).equals(normalizedTerm)
                  || s.hasSynonym(language, normalizedTerm))
          .toList();
    }

    @Override
    public List<Skill> search(
        String q, Language language, int limit, boolean includeRetired, SkillType type) {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public List<Skill> findAll() {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public void save(Skill skill) {
      byCode.put(skill.code().value(), skill);
    }
  }

  static final class Occupations implements OccupationRepository {
    final Map<String, Occupation> byCode = new LinkedHashMap<>();

    @Override
    public Optional<Occupation> findByCode(OccupationCode code) {
      return Optional.ofNullable(byCode.get(code.value()));
    }

    @Override
    public List<Occupation> findChildren(OccupationCode parent) {
      return byCode.values().stream().filter(o -> Objects.equals(o.parent(), parent)).toList();
    }

    @Override
    public List<Occupation> search(String q, Language l, int limit, boolean includeRetired) {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public List<Occupation> findAll() {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public void save(Occupation o) {
      byCode.put(o.code().value(), o);
    }
  }

  static final class Programs implements TrainingProgramRepository {
    final Map<String, TrainingProgram> byCode = new LinkedHashMap<>();

    @Override
    public Optional<TrainingProgram> findByCode(TrainingProgramCode code) {
      return Optional.ofNullable(byCode.get(code.value()));
    }

    @Override
    public List<TrainingProgram> search(String q, Language l, int limit, boolean includeRetired) {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public List<TrainingProgram> findAll() {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public void save(TrainingProgram p) {
      byCode.put(p.code().value(), p);
    }
  }

  static final class Lists implements ReferenceListRepository {
    final Map<ReferenceListKey, ReferenceList> byKey = new EnumMap<>(ReferenceListKey.class);

    @Override
    public Optional<ReferenceList> findByKey(ReferenceListKey key) {
      return Optional.ofNullable(byKey.get(key));
    }

    @Override
    public void save(ReferenceList list) {
      byKey.put(list.key(), list);
    }
  }
}
