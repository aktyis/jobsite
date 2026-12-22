package org.jobsite.cvjobanalysis.integration.support;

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
 * Fake of the BC-02 {@link TaxonomyReader} contract. Skills {@code S-ACCOUNTING} "Accounting" /
 * "محاسبة" (synonym "Bookkeeping"), {@code S-EXCEL} "Excel" / "إكسل" (synonym "MS Excel"), {@code
 * S-SQL}, {@code S-OLD} (RETIRED); occupation {@code OCC-ACCOUNTANT} "Accountant" / "محاسب" (BC-02
 * occupations carry no synonyms); training {@code TP-FIRST-AID}; education levels SECONDARY 2,
 * DIPLOMA 3, BACHELOR 4 (rank = item {@code order}, C-4). {@code findSkillsByTerm} matches a label
 * or a synonym in the given language, ignoring case.
 */
public final class FakeUpstreamTaxonomyReader implements TaxonomyReader {

  private final AtomicLong version = new AtomicLong(4);
  private final Map<String, SkillView> skills = new LinkedHashMap<>();

  public FakeUpstreamTaxonomyReader() {
    skill("S-ACCOUNTING", "محاسبة", "Accounting", "Bookkeeping", TaxonomyItemStatus.ACTIVE);
    skill("S-EXCEL", "إكسل", "Excel", "MS Excel", TaxonomyItemStatus.ACTIVE);
    skill("S-SQL", "إس كيو إل", "SQL", null, TaxonomyItemStatus.ACTIVE);
    skill("S-OLD", "أداة قديمة", "Legacy Tool", null, TaxonomyItemStatus.RETIRED);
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
    return Optional.ofNullable(skills.get(code.value()));
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    return codes.stream().map(this::findSkill).flatMap(Optional::stream).toList();
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    return skills.values().stream()
        .sorted(Comparator.comparing(s -> s.code().value()))
        .limit(options.limit())
        .toList();
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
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
        "محاسب",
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
    return code.value().equals("TP-FIRST-AID")
        ? Optional.of(
            new TrainingProgramView(
                code,
                "إسعافات أولية",
                "First aid",
                "Red Crescent",
                TaxonomyItemStatus.ACTIVE,
                null))
        : Optional.empty();
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    return List.of();
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    if (key != ReferenceListKey.EDUCATION_LEVEL) {
      return Optional.empty();
    }
    return Optional.of(
        new ReferenceListView(
            key, true, List.of(item("SECONDARY", 2), item("DIPLOMA", 3), item("BACHELOR", 4))));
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
