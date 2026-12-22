package org.jobsite.cvjobanalysis.acceptance.support;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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

/**
 * Port-shaped fake of the taxonomy (slice plan S0). Skills: {@link Codes#ACCOUNTING} "Accounting" /
 * "محاسبة" (EN synonym "Bookkeeping"), {@link Codes#EXCEL} "Excel" / "إكسل" (EN synonym "MS
 * Excel"), {@link Codes#SQL} "SQL" / "إس كيو إل", {@link Codes#WELDING} "Welding" / "لحام", {@link
 * Codes#LEGACY} "Legacy Tool" (RETIRED). Occupations: {@link Codes#ACCOUNTANT} "Accountant" /
 * "محاسب" (EN synonym "bookkeeper"), {@link Codes#DEVELOPER} "Software Developer" / "مطور برمجيات".
 * Education: BACHELOR rank 4, DIPLOMA 3, SECONDARY 2. Training: {@link Codes#FIRST_AID}.
 *
 * <p>Exact-term lookup compares canonical forms (case, whitespace, alef forms, tashkeel, tatweel)
 * so it does not depend on whether the module canonicalizes the text before asking. {@code
 * searchSkillCandidates} / {@code searchOccupationCandidates} return every known item (no score, as
 * BC-02, XR-48); the module scores them.
 */
public final class FakeTaxonomyReader implements TaxonomyReader {

  private final Map<SkillCode, SkillInfo> skills = new LinkedHashMap<>();
  private final Map<OccupationCode, OccupationInfo> occupations = new LinkedHashMap<>();
  private final Map<TrainingProgramCode, CodeStatus> training = new LinkedHashMap<>();
  private final Map<String, EducationLevel> education = new LinkedHashMap<>();
  private TaxonomyVersion version = new TaxonomyVersion(4);

  public FakeTaxonomyReader() {
    skill(Codes.ACCOUNTING, "محاسبة", "Accounting", List.of("Bookkeeping"), CodeStatus.ACTIVE);
    skill(Codes.EXCEL, "إكسل", "Excel", List.of("MS Excel"), CodeStatus.ACTIVE);
    skill(Codes.SQL, "إس كيو إل", "SQL", List.of(), CodeStatus.ACTIVE);
    skill(Codes.WELDING, "لحام", "Welding", List.of(), CodeStatus.ACTIVE);
    skill(Codes.LEGACY, "أداة قديمة", "Legacy Tool", List.of(), CodeStatus.RETIRED);
    occupation(Codes.ACCOUNTANT, "محاسب", "Accountant", List.of("bookkeeper"));
    occupation(Codes.DEVELOPER, "مطور برمجيات", "Software Developer", List.of());
    training.put(Codes.FIRST_AID, CodeStatus.ACTIVE);
    education.put(Codes.BACHELOR, new EducationLevel(Codes.BACHELOR, 4));
    education.put(Codes.DIPLOMA, new EducationLevel(Codes.DIPLOMA, 3));
    education.put(Codes.SECONDARY, new EducationLevel(Codes.SECONDARY, 2));
  }

  // ------------------------------------------------------------------ programming

  public FakeTaxonomyReader skill(
      SkillCode code, String ar, String en, List<String> enSynonyms, CodeStatus status) {
    skills.put(
        code,
        new SkillInfo(
            code,
            status,
            SkillType.HARD,
            new LocalizedText(ar, en),
            Map.of(Language.EN, enSynonyms, Language.AR, List.of())));
    return this;
  }

  public FakeTaxonomyReader occupation(
      OccupationCode code, String ar, String en, List<String> enSynonyms) {
    occupations.put(
        code,
        new OccupationInfo(
            code,
            CodeStatus.ACTIVE,
            new LocalizedText(ar, en),
            Map.of(Language.EN, enSynonyms, Language.AR, List.of())));
    return this;
  }

  /** A new taxonomy release number (what {@code currentVersion()} answers from now on). */
  public FakeTaxonomyReader version(long value) {
    version = new TaxonomyVersion(value);
    return this;
  }

  public FakeTaxonomyReader retire(SkillCode code) {
    SkillInfo s = skills.get(code);
    skills.put(code, new SkillInfo(code, CodeStatus.RETIRED, s.type(), s.label(), s.synonyms()));
    return this;
  }

  // ------------------------------------------------------------------ port

  @Override
  public TaxonomyVersion currentVersion() {
    return version;
  }

  @Override
  public Optional<SkillInfo> skill(SkillCode code) {
    return Optional.ofNullable(skills.get(code));
  }

  @Override
  public List<SkillCode> findSkillsByExactTerm(String text, Language language) {
    String wanted = canon(text);
    List<SkillCode> found = new ArrayList<>();
    for (SkillInfo s : sortedSkills()) {
      List<String> terms = new ArrayList<>(s.synonyms().getOrDefault(language, List.of()));
      terms.add(s.label().in(language));
      if (terms.stream().map(FakeTaxonomyReader::canon).anyMatch(wanted::equals)) {
        found.add(s.code());
      }
    }
    return found;
  }

  @Override
  public List<SkillInfo> searchSkillCandidates(String text, Language language, int limit) {
    return sortedSkills().stream().limit(limit).toList();
  }

  @Override
  public List<OccupationInfo> searchOccupationCandidates(
      String text, Language language, int limit) {
    return occupations.values().stream().limit(limit).toList();
  }

  @Override
  public Optional<CodeStatus> occupationStatus(OccupationCode code) {
    return Optional.ofNullable(occupations.get(code)).map(OccupationInfo::status);
  }

  @Override
  public Optional<CodeStatus> trainingProgramStatus(TrainingProgramCode code) {
    return Optional.ofNullable(training.get(code));
  }

  @Override
  public Optional<EducationLevel> educationLevel(String code) {
    return Optional.ofNullable(education.get(code));
  }

  @Override
  public Optional<LocalizedText> occupationLabel(OccupationCode code) {
    return Optional.ofNullable(occupations.get(code)).map(OccupationInfo::label);
  }

  // ------------------------------------------------------------------ helpers

  private List<SkillInfo> sortedSkills() {
    return skills.values().stream()
        .sorted(java.util.Comparator.comparing(s -> s.code().value()))
        .toList();
  }

  private static String canon(String s) {
    String t = Normalizer.normalize(s, Normalizer.Form.NFKD);
    t = t.replaceAll("[\\u064B-\\u065F\\u0640]", "");
    t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا');
    return t.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
  }
}
