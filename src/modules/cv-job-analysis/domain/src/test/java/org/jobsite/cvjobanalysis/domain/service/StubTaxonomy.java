package org.jobsite.cvjobanalysis.domain.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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

/** Small in-memory taxonomy for the domain unit tests. */
final class StubTaxonomy implements TaxonomyReader {

  final Map<SkillCode, SkillInfo> skills = new LinkedHashMap<>();
  final Map<OccupationCode, OccupationInfo> occupations = new LinkedHashMap<>();
  final Map<String, EducationLevel> education = new LinkedHashMap<>();
  final Map<TrainingProgramCode, CodeStatus> training = new LinkedHashMap<>();

  /** When set, searchSkillCandidates returns exactly these. */
  List<SkillInfo> candidates;

  StubTaxonomy skill(String code, String ar, String en, CodeStatus status, String... enSynonyms) {
    SkillInfo s =
        new SkillInfo(
            new SkillCode(code),
            status,
            SkillType.HARD,
            new LocalizedText(ar, en),
            Map.of(Language.EN, List.of(enSynonyms), Language.AR, List.of()));
    skills.put(s.code(), s);
    return this;
  }

  StubTaxonomy occupation(String code, String ar, String en, String... enSynonyms) {
    OccupationInfo o =
        new OccupationInfo(
            new OccupationCode(code),
            CodeStatus.ACTIVE,
            new LocalizedText(ar, en),
            Map.of(Language.EN, List.of(enSynonyms), Language.AR, List.of()));
    occupations.put(o.code(), o);
    return this;
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return new TaxonomyVersion(3);
  }

  @Override
  public Optional<SkillInfo> skill(SkillCode code) {
    return Optional.ofNullable(skills.get(code));
  }

  @Override
  public List<SkillCode> findSkillsByExactTerm(String text, Language language) {
    String wanted = TextSimilarity.canonical(text);
    List<SkillCode> out = new ArrayList<>();
    for (SkillInfo s : skills.values()) {
      List<String> terms = new ArrayList<>(s.synonyms().getOrDefault(language, List.of()));
      terms.add(s.label().in(language));
      if (terms.stream().map(TextSimilarity::canonical).anyMatch(wanted::equals)) {
        out.add(s.code());
      }
    }
    return out;
  }

  @Override
  public List<SkillInfo> searchSkillCandidates(String text, Language language, int limit) {
    return candidates != null ? candidates : List.copyOf(skills.values());
  }

  @Override
  public List<OccupationInfo> searchOccupationCandidates(
      String text, Language language, int limit) {
    return List.copyOf(occupations.values());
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
}
