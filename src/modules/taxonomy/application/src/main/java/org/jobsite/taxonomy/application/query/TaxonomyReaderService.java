package org.jobsite.taxonomy.application.query;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.domain.service.TermNormalizer;

/**
 * The module's Open Host Service (BC-02 §9.3) over the published item tables only, so proposals
 * stay invisible (INV-BC02-11). Search and list exclude RETIRED items by default; lookups by code
 * return them with status and replacement (INV-BC02-05).
 */
public final class TaxonomyReaderService implements TaxonomyReader {

  /** Default and maximum result size of a search. */
  public static final int DEFAULT_LIMIT = 20;

  public static final int MAX_LIMIT = 100;

  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;
  private final TaxonomyReleaseRepository releases;
  private final TermNormalizer normalizer = new TermNormalizer();

  public TaxonomyReaderService(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists,
      TaxonomyReleaseRepository releases) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
    this.releases = Objects.requireNonNull(releases, "releases");
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return releases
        .latestVersion()
        .orElseThrow(() -> new IllegalStateException("no taxonomy release exists"));
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    return skills.findByCode(code).map(ContractViews::skill);
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    return skills.findByCodes(codes).stream().map(ContractViews::skill).toList();
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    String q = normalized(query, language);
    if (q == null) {
      return List.of();
    }
    SkillSearchOptions o = options == null ? new SkillSearchOptions(0, false, null) : options;
    return skills
        .search(
            q,
            language,
            limit(o.limit()),
            o.includeRetired(),
            ContractViews.toDomain(o.skillType()))
        .stream()
        .map(ContractViews::skill)
        .toList();
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    String t = normalized(term, language);
    if (t == null) {
      return List.of();
    }
    return skills.findActiveByNormalizedTerm(language, t).stream()
        .map(ContractViews::skill)
        .toList();
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    return occupations.findByCode(code).map(ContractViews::occupation);
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    return searchOccupations(query, language, limit, false, null);
  }

  /** Occupation search with the retired flag and an optional parent filter. */
  public List<OccupationView> searchOccupations(
      String query, Language language, int limit, boolean includeRetired, OccupationCode parent) {
    String q = normalized(query, language);
    if (q == null) {
      return List.of();
    }
    int max = limit(limit);
    return occupations
        .search(q, language, parent == null ? max : MAX_LIMIT * 10, includeRetired)
        .stream()
        .filter(o -> parent == null || parent.equals(o.parent()))
        .limit(max)
        .map(ContractViews::occupation)
        .toList();
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    return occupations.findChildren(parent).stream()
        .filter(o -> o.isActive())
        .map(ContractViews::occupation)
        .toList();
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    return trainingPrograms.findByCode(code).map(ContractViews::trainingProgram);
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    return searchTrainingPrograms(query, language, limit, false);
  }

  /** Training program search with the retired flag. */
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit, boolean includeRetired) {
    String q = normalized(query, language);
    if (q == null) {
      return List.of();
    }
    return trainingPrograms.search(q, language, limit(limit), includeRetired).stream()
        .map(ContractViews::trainingProgram)
        .toList();
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    if (key == null) {
      return Optional.empty();
    }
    var domainKey = ContractViews.toDomain(key);
    ReferenceList list =
        referenceLists.findByKey(domainKey).orElseGet(() -> ReferenceList.empty(domainKey));
    return Optional.of(ContractViews.referenceList(list, includeRetired));
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion version) {
    return releases.findByVersion(version).map(ContractViews::release);
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    return releases.findSince(exclusive).stream().map(ContractViews::release).toList();
  }

  private String normalized(String text, Language language) {
    if (text == null || language == null) {
      return null;
    }
    String n = normalizer.normalize(text, language);
    return n.isEmpty() ? null : n;
  }

  static int limit(int requested) {
    if (requested <= 0) {
      return DEFAULT_LIMIT;
    }
    return Math.min(requested, MAX_LIMIT);
  }
}
