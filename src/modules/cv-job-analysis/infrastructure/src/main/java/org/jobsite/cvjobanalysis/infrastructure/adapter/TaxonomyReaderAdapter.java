package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.OccupationInfo;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-02 as the {@link TaxonomyReader} port. Lookups by code are cached per taxonomy version (a new
 * release starts an empty cache, so a stale answer never outlives its version); the BC-02 bean is
 * resolved at call time, never in the constructor (host bean-cycle risk).
 */
public final class TaxonomyReaderAdapter implements TaxonomyReader {

  private static final class Cache {
    final long version;
    final Map<String, Optional<SkillInfo>> skills = new ConcurrentHashMap<>();
    volatile Map<String, EducationLevel> educationLevels;

    Cache(long version) {
      this.version = version;
    }
  }

  private final ObjectProvider<org.jobsite.taxonomy.contracts.api.TaxonomyReader> upstream;
  private volatile Cache cache = new Cache(-1);

  public TaxonomyReaderAdapter(
      ObjectProvider<org.jobsite.taxonomy.contracts.api.TaxonomyReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  private org.jobsite.taxonomy.contracts.api.TaxonomyReader reader() {
    return upstream.getObject();
  }

  private Cache cacheForCurrentVersion() {
    long v = reader().currentVersion().value();
    Cache c = cache;
    if (c.version != v) {
      c = new Cache(v);
      cache = c;
    }
    return c;
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return reader().currentVersion();
  }

  @Override
  public Optional<SkillInfo> skill(SkillCode code) {
    return cacheForCurrentVersion()
        .skills
        .computeIfAbsent(
            code.value(), k -> reader().findSkill(code).map(TaxonomyReaderAdapter::skill));
  }

  @Override
  public List<SkillCode> findSkillsByExactTerm(String text, Language language) {
    return reader().findSkillsByTerm(text, language).stream().map(SkillView::code).toList();
  }

  @Override
  public List<SkillInfo> searchSkillCandidates(String text, Language language, int limit) {
    return reader()
        .searchSkills(text, language, new SkillSearchOptions(limit, false, null))
        .stream()
        .map(TaxonomyReaderAdapter::skill)
        .toList();
  }

  @Override
  public List<OccupationInfo> searchOccupationCandidates(
      String text, Language language, int limit) {
    return reader().searchOccupations(text, language, limit).stream()
        .map(TaxonomyReaderAdapter::occupation)
        .toList();
  }

  @Override
  public Optional<CodeStatus> occupationStatus(OccupationCode code) {
    return reader().findOccupation(code).map(o -> status(o.status()));
  }

  @Override
  public Optional<CodeStatus> trainingProgramStatus(TrainingProgramCode code) {
    return reader().findTrainingProgram(code).map(t -> status(t.status()));
  }

  @Override
  public Optional<EducationLevel> educationLevel(String code) {
    if (code == null) {
      return Optional.empty();
    }
    Cache c = cacheForCurrentVersion();
    Map<String, EducationLevel> levels = c.educationLevels;
    if (levels == null) {
      Map<String, EducationLevel> loaded = new ConcurrentHashMap<>();
      reader()
          .referenceList(ReferenceListKey.EDUCATION_LEVEL, false)
          .ifPresent(list -> {
            for (ReferenceItemView item : list.items()) {
              if (item.status() == TaxonomyItemStatus.ACTIVE) {
                loaded.put(item.code(), new EducationLevel(item.code(), item.order()));
              }
            }
          });
      c.educationLevels = loaded;
      levels = loaded;
    }
    return Optional.ofNullable(levels.get(code));
  }

  @Override
  public Optional<LocalizedText> occupationLabel(OccupationCode code) {
    return reader().findOccupation(code).map(o -> new LocalizedText(o.labelAr(), o.labelEn()));
  }

  private static SkillInfo skill(SkillView s) {
    List<String> ar = new ArrayList<>();
    List<String> en = new ArrayList<>();
    for (TermView t : s.synonyms()) {
      (t.language() == Language.AR ? ar : en).add(t.term());
    }
    return new SkillInfo(
        s.code(),
        status(s.status()),
        SkillType.valueOf(s.skillType().name()),
        new LocalizedText(s.labelAr(), s.labelEn()),
        Map.of(Language.AR, ar, Language.EN, en));
  }

  private static OccupationInfo occupation(OccupationView o) {
    return new OccupationInfo(
        o.code(),
        status(o.status()),
        new LocalizedText(o.labelAr(), o.labelEn()),
        Map.of(Language.AR, List.of(), Language.EN, List.of()));
  }

  private static CodeStatus status(TaxonomyItemStatus s) {
    return s == TaxonomyItemStatus.ACTIVE ? CodeStatus.ACTIVE : CodeStatus.RETIRED;
  }
}
