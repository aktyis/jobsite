package org.jobsite.taxonomy.application.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/** In-memory repositories for the application unit tests, with failure knobs. */
final class AppFakes {

  private AppFakes() {}

  static final class Skills implements SkillRepository {
    final Map<String, Skill> byCode = new LinkedHashMap<>();
    RuntimeException onSave;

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
          .filter(s -> s.hasSynonym(language, normalizedTerm))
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
      if (onSave != null) {
        throw onSave;
      }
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
    final Map<String, org.jobsite.taxonomy.domain.model.TrainingProgram> byCode =
        new LinkedHashMap<>();

    @Override
    public Optional<org.jobsite.taxonomy.domain.model.TrainingProgram> findByCode(
        TrainingProgramCode code) {
      return Optional.ofNullable(byCode.get(code.value()));
    }

    @Override
    public List<org.jobsite.taxonomy.domain.model.TrainingProgram> search(
        String q, Language l, int limit, boolean includeRetired) {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public List<org.jobsite.taxonomy.domain.model.TrainingProgram> findAll() {
      return new ArrayList<>(byCode.values());
    }

    @Override
    public void save(org.jobsite.taxonomy.domain.model.TrainingProgram p) {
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

  static final class ChangeSets implements TaxonomyChangeSetRepository {
    TaxonomyChangeSet stored;
    int saves;
    RuntimeException onSave;

    /** Overrides what the pessimistic lock returns (default: the stored set). */
    Function<ChangeSetId, Optional<TaxonomyChangeSet>> forUpdate;

    @Override
    public Optional<TaxonomyChangeSet> findOpen() {
      return Optional.ofNullable(stored).filter(TaxonomyChangeSet::isOpen);
    }

    @Override
    public Optional<TaxonomyChangeSet> findOpenForUpdate() {
      return findOpen();
    }

    @Override
    public Optional<TaxonomyChangeSet> findByIdForUpdate(ChangeSetId id) {
      if (forUpdate != null) {
        return forUpdate.apply(id);
      }
      return Optional.ofNullable(stored).filter(c -> c.id().equals(id));
    }

    @Override
    public void save(TaxonomyChangeSet changeSet) {
      if (onSave != null) {
        throw onSave;
      }
      saves++;
      stored = changeSet;
    }
  }

  static final class Releases implements TaxonomyReleaseRepository {
    final Map<Long, TaxonomyRelease> byVersion = new LinkedHashMap<>();
    RuntimeException onSave;

    @Override
    public Optional<TaxonomyVersion> latestVersion() {
      return byVersion.keySet().stream().max(Long::compare).map(TaxonomyVersion::new);
    }

    @Override
    public Optional<TaxonomyRelease> findByVersion(TaxonomyVersion version) {
      return Optional.ofNullable(byVersion.get(version.value()));
    }

    @Override
    public List<TaxonomyRelease> findSince(TaxonomyVersion exclusive) {
      return List.of();
    }

    @Override
    public List<TaxonomyRelease> findPage(int page, int size) {
      return List.of();
    }

    @Override
    public long count() {
      return byVersion.size();
    }

    @Override
    public void save(TaxonomyRelease release) {
      if (onSave != null) {
        throw onSave;
      }
      byVersion.put(release.version().value(), release);
    }
  }

  static final class Events implements EventPublisher {
    final List<IntegrationEvent> published = new ArrayList<>();

    @Override
    public void publish(IntegrationEvent event) {
      published.add(event);
    }

    @Override
    public void publishAll(Collection<? extends IntegrationEvent> events) {
      published.addAll(events);
    }
  }
}
