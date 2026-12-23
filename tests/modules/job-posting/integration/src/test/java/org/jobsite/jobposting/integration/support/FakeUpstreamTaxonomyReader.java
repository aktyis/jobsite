package org.jobsite.jobposting.integration.support;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/**
 * Fake of the BC-02 {@link TaxonomyReader} contract with the codes BC-07 needs: skills {@code
 * S-JAVA}, {@code S-SQL}, {@code S-EXCEL} (active) and {@code S-OLD} (retired); occupations {@code
 * OCC-2512} (active) and {@code OCC-0001} (retired); reference lists EDUCATION_LEVEL, GOVERNORATE
 * (attribute {@code region}), LOCALITY, LANGUAGE_LEVEL. Unknown skill codes are not returned by
 * {@code findSkills} (Q-BC07-P10). Methods BC-07 does not call throw.
 */
public final class FakeUpstreamTaxonomyReader implements TaxonomyReader {

  public static final String JAVA = "S-JAVA";
  public static final String SQL = "S-SQL";
  public static final String EXCEL = "S-EXCEL";
  public static final String RETIRED_SKILL = "S-OLD";
  public static final String DEVELOPER = "OCC-2512";
  public static final String RETIRED_OCCUPATION = "OCC-0001";
  public static final String BACHELOR = "BACHELOR";
  public static final String RAMALLAH = "RAMALLAH";
  public static final String HEBRON = "HEBRON";
  public static final String GAZA = "GAZA";
  public static final String AL_BIREH = "AL_BIREH";
  public static final String DURA = "DURA";
  public static final String RETIRED_GOVERNORATE = "OLD_GOV";

  private final Map<String, TaxonomyItemStatus> skills = new ConcurrentHashMap<>();
  private final Map<String, TaxonomyItemStatus> occupations = new ConcurrentHashMap<>();

  public FakeUpstreamTaxonomyReader() {
    reset();
  }

  public void reset() {
    skills.clear();
    skills.putAll(
        Map.of(
            JAVA, TaxonomyItemStatus.ACTIVE,
            SQL, TaxonomyItemStatus.ACTIVE,
            EXCEL, TaxonomyItemStatus.ACTIVE,
            RETIRED_SKILL, TaxonomyItemStatus.RETIRED));
    occupations.clear();
    occupations.putAll(
        Map.of(
            DEVELOPER, TaxonomyItemStatus.ACTIVE,
            RETIRED_OCCUPATION, TaxonomyItemStatus.RETIRED));
  }

  private static SkillView skill(String code, TaxonomyItemStatus status) {
    return new SkillView(
        new SkillCode(code),
        code + " ar",
        code + " en",
        SkillType.HARD,
        status,
        null,
        List.of(),
        new TaxonomyVersion(1));
  }

  private static ReferenceItemView item(
      String code, int order, Map<String, String> attributes, TaxonomyItemStatus status) {
    return new ReferenceItemView(code, code + " ar", code + " en", order, attributes, status);
  }

  private static List<ReferenceItemView> list(ReferenceListKey key) {
    return switch (key) {
      case EDUCATION_LEVEL ->
          List.of(
              item("SECONDARY", 2, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("DIPLOMA", 3, Map.of(), TaxonomyItemStatus.ACTIVE),
              item(BACHELOR, 4, Map.of(), TaxonomyItemStatus.ACTIVE));
      case GOVERNORATE ->
          List.of(
              item(RAMALLAH, 1, Map.of("region", "WEST_BANK"), TaxonomyItemStatus.ACTIVE),
              item(HEBRON, 2, Map.of("region", "WEST_BANK"), TaxonomyItemStatus.ACTIVE),
              item(GAZA, 3, Map.of("region", "GAZA"), TaxonomyItemStatus.ACTIVE),
              item(RETIRED_GOVERNORATE, 4, Map.of("region", "GAZA"), TaxonomyItemStatus.RETIRED));
      case LOCALITY ->
          List.of(
              item(AL_BIREH, 1, Map.of("governorate", RAMALLAH), TaxonomyItemStatus.ACTIVE),
              item(DURA, 2, Map.of("governorate", HEBRON), TaxonomyItemStatus.ACTIVE));
      case LANGUAGE_LEVEL ->
          List.of(
              item("BASIC", 1, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("INTERMEDIATE", 2, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("ADVANCED", 3, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("FLUENT", 4, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("NATIVE", 5, Map.of(), TaxonomyItemStatus.ACTIVE),
              item("OBSOLETE", 6, Map.of(), TaxonomyItemStatus.RETIRED));
      default -> List.of();
    };
  }

  /** Retires a skill (it stays known with status RETIRED). */
  public void retireSkill(String code) {
    skills.put(code, TaxonomyItemStatus.RETIRED);
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    List<ReferenceItemView> items = list(key);
    if (items.isEmpty()) {
      return Optional.empty();
    }
    List<ReferenceItemView> visible =
        includeRetired
            ? items
            : items.stream().filter(i -> i.status() == TaxonomyItemStatus.ACTIVE).toList();
    return Optional.of(new ReferenceListView(key, true, visible));
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    Map<String, SkillView> found = new LinkedHashMap<>();
    for (SkillCode c : Set.copyOf(codes)) {
      TaxonomyItemStatus s = skills.get(c.value());
      if (s != null) {
        found.put(c.value(), skill(c.value(), s));
      }
    }
    return List.copyOf(found.values());
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    TaxonomyItemStatus s = skills.get(code.value());
    return s == null ? Optional.empty() : Optional.of(skill(code.value(), s));
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    TaxonomyItemStatus s = occupations.get(code.value());
    return s == null
        ? Optional.empty()
        : Optional.of(
            new OccupationView(code, code.value() + " ar", code.value() + " en", null, s, null));
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return new TaxonomyVersion(1);
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion version) {
    throw new UnsupportedOperationException("not used by BC-07");
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    throw new UnsupportedOperationException("not used by BC-07");
  }
}
