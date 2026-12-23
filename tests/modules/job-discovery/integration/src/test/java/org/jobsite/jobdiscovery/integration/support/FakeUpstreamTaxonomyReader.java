package org.jobsite.jobdiscovery.integration.support;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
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
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/**
 * Fake of the BC-02 {@link TaxonomyReader} contract for BC-12: skills {@code S1}..{@code S4}
 * (ACTIVE) and {@code S9} (RETIRED); education levels HIGH_SCHOOL 1, DIPLOMA 2, BACHELOR 3, MASTER
 * 4; industries {@code IT}, {@code FINANCE}; governorates {@code PS-RBH}, {@code PS-NBS}, {@code
 * PS-HBN}; locality {@code RBH-CITY}, {@code RBH-BIREH}; training program {@code TP1}.
 */
public final class FakeUpstreamTaxonomyReader implements TaxonomyReader {

  private final AtomicLong version = new AtomicLong(4);
  private volatile boolean unavailable;
  private final Map<String, SkillView> skills = new LinkedHashMap<>();

  public FakeUpstreamTaxonomyReader() {
    skill("S1", "s1 ar", "Skill 1", null, TaxonomyItemStatus.ACTIVE);
    skill("S2", "s2 ar", "Skill 2", null, TaxonomyItemStatus.ACTIVE);
    skill("S3", "s3 ar", "Skill 3", null, TaxonomyItemStatus.ACTIVE);
    skill("S4", "s4 ar", "Skill 4", null, TaxonomyItemStatus.ACTIVE);
    skill("S9", "s9 ar", "Skill 9", null, TaxonomyItemStatus.RETIRED);
  }

  private void skill(String code, String ar, String en, String enSynonym, TaxonomyItemStatus s) {
    skills.put(
        code,
        new SkillView(
            new SkillCode(code),
            ar,
            en,
            SkillType.HARD,
            s,
            null,
            enSynonym == null ? List.of() : List.of(new TermView(Language.EN, enSynonym)),
            new TaxonomyVersion(1)));
  }

  /** While true the skill and reference-list reads throw, like a failing upstream. */
  public void unavailable(boolean value) {
    unavailable = value;
  }

  public void reset() {
    unavailable = false;
  }

  private void check() {
    if (unavailable) {
      throw new IllegalStateException("BC-02 is down (integration test)");
    }
  }

  public void version(long value) {
    version.set(value);
  }

  private static String canon(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFKD).strip().toLowerCase(Locale.ROOT);
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return new TaxonomyVersion(version.get());
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    check();
    return Optional.ofNullable(skills.get(code.value()));
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    check();
    return codes.stream().map(this::findSkill).flatMap(Optional::stream).toList();
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    check();
    return skills.values().stream()
        .sorted(Comparator.comparing(s -> s.code().value()))
        .limit(options.limit())
        .toList();
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    check();
    String wanted = canon(term);
    List<SkillView> found = new ArrayList<>();
    for (SkillView s : skills.values()) {
      List<String> terms = new ArrayList<>();
      terms.add(language == Language.AR ? s.labelAr() : s.labelEn());
      s.synonyms().stream().filter(t -> t.language() == language).forEach(t -> terms.add(t.term()));
      if (terms.stream().map(FakeUpstreamTaxonomyReader::canon).anyMatch(wanted::equals)) {
        found.add(s);
      }
    }
    return found;
  }

  private static OccupationView accountant() {
    return new OccupationView(
        new OccupationCode("OCC-ACCOUNTANT"),
        "occupation ar",
        "Accountant",
        null,
        TaxonomyItemStatus.ACTIVE,
        null);
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    return code.value().equals("OCC-ACCOUNTANT") ? Optional.of(accountant()) : Optional.empty();
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    return List.of(accountant());
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    return List.of();
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    return code.value().equals("TP1")
        ? Optional.of(
            new TrainingProgramView(
                code, "training ar", "First aid", "Red Crescent", TaxonomyItemStatus.ACTIVE, null))
        : Optional.empty();
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    return List.of();
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    check();
    List<ReferenceItemView> items =
        switch (key) {
          case EDUCATION_LEVEL ->
              List.of(
                  item("HIGH_SCHOOL", 1),
                  item("DIPLOMA", 2),
                  item("BACHELOR", 3),
                  item("MASTER", 4));
          case INDUSTRY -> List.of(item("IT", 1), item("FINANCE", 2));
          case GOVERNORATE -> List.of(item("PS-RBH", 1), item("PS-NBS", 2), item("PS-HBN", 3));
          case LOCALITY -> List.of(item("RBH-CITY", 1), item("RBH-BIREH", 2));
          default -> List.of();
        };
    return items.isEmpty()
        ? Optional.empty()
        : Optional.of(new ReferenceListView(key, true, items));
  }

  private static ReferenceItemView item(String code, int order) {
    return new ReferenceItemView(
        code, code + " ar", code + " en", order, Map.of(), TaxonomyItemStatus.ACTIVE);
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion v) {
    return Optional.empty();
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    return List.of();
  }
}
