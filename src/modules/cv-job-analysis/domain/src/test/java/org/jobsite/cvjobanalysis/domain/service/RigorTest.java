package org.jobsite.cvjobanalysis.domain.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.ExperienceSummary;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.LanguageProficiency;
import org.jobsite.cvjobanalysis.domain.model.MatchKind;
import org.jobsite.cvjobanalysis.domain.model.QueryTerm;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.model.TermOrigin;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.PostingSource;
import org.jobsite.cvjobanalysis.domain.port.SeekerPreferences;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;
import org.junit.jupiter.api.Test;

/**
 * Boundary and field-by-field tests: every branch of the pure services has a test that fails
 * without it.
 */
class RigorTest {

  private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");

  // ------------------------------------------------------------------ fingerprint

  private static PostingData posting(Function<PostingData, PostingData> change) {
    PostingData base =
        new PostingData(
            new JobPostingId(new UUID(0, 1)),
            new EmployerId(new UUID(0, 2)),
            PostingSource.EMPLOYER,
            "Title",
            Language.EN,
            "Summary",
            Language.EN,
            new OccupationCode("O1"),
            List.of(new StructuredSkill(new SkillCode("S1"), SkillImportance.REQUIRED)),
            "BACHELOR",
            new ExperienceRange(1, 2),
            WorkArrangement.PHYSICAL,
            new Location("GAZA", null),
            new SalaryRange(BigDecimal.TEN, null, Currency.getInstance("ILS")),
            List.of(new LanguageProficiency(Language.EN, "B2")),
            "ANY");
    return change.apply(base);
  }

  @Test
  void everyAnalysisRelevantFieldChangesTheFingerprint() {
    String base = PostingFingerprint.of(posting(p -> p));
    assertThat(base).matches("[0-9a-f]{64}");
    List<Function<PostingData, PostingData>> changes = new ArrayList<>();
    changes.add(p -> with(p, 2, PostingSource.PARTNER));
    changes.add(p -> with(p, 1, new EmployerId(new UUID(0, 9))));
    changes.add(p -> with(p, 3, "Other"));
    changes.add(p -> with(p, 4, Language.AR));
    changes.add(p -> with(p, 5, "Other summary"));
    changes.add(p -> with(p, 6, Language.AR));
    changes.add(p -> with(p, 7, new OccupationCode("O2")));
    changes.add(p ->
        with(p, 8, List.of(new StructuredSkill(new SkillCode("S1"), SkillImportance.PREFERRED))));
    changes.add(p -> with(p, 9, "DIPLOMA"));
    changes.add(p -> with(p, 10, new ExperienceRange(1, 3)));
    changes.add(p -> with(p, 11, WorkArrangement.ONLINE));
    changes.add(p -> with(p, 12, new Location("GAZA", "CITY")));
    changes.add(p ->
        with(p, 13, new SalaryRange(BigDecimal.TEN, BigDecimal.TEN, Currency.getInstance("ILS"))));
    changes.add(p -> with(p, 14, List.of(new LanguageProficiency(Language.EN, "C1"))));
    changes.add(p -> with(p, 15, "FEMALE"));
    Set<String> seen = new HashSet<>(Set.of(base));
    for (var c : changes) {
      assertThat(seen.add(PostingFingerprint.of(posting(c)))).isTrue();
    }
  }

  @Test
  void skillOrderDoesNotChangeTheFingerprint() {
    var a = new StructuredSkill(new SkillCode("S1"), SkillImportance.REQUIRED);
    var b = new StructuredSkill(new SkillCode("S2"), SkillImportance.REQUIRED);
    assertThat(PostingFingerprint.of(posting(p -> with(p, 8, List.of(a, b)))))
        .isEqualTo(PostingFingerprint.of(posting(p -> with(p, 8, List.of(b, a)))));
  }

  /** Copies a posting with component {@code index} replaced. */
  private static PostingData with(PostingData p, int index, Object value) {
    Object[] v = {
      p.id(),
      p.employerId(),
      p.source(),
      p.title(),
      p.titleLanguage(),
      p.summary(),
      p.summaryLanguage(),
      p.occupation(),
      p.requiredSkills(),
      p.educationLevelCode(),
      p.experience(),
      p.arrangement(),
      p.location(),
      p.salary(),
      p.languages(),
      p.genderRequirement()
    };
    // index 1 = employer, 2 = source, then the components in declaration order from title (3)
    int[] slot = {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15};
    v[slot[index]] = value;
    return new PostingData(
        (JobPostingId) v[0],
        (EmployerId) v[1],
        (PostingSource) v[2],
        (String) v[3],
        (Language) v[4],
        (String) v[5],
        (Language) v[6],
        (OccupationCode) v[7],
        castSkills(v[8]),
        (String) v[9],
        (ExperienceRange) v[10],
        (WorkArrangement) v[11],
        (Location) v[12],
        (SalaryRange) v[13],
        castLanguages(v[14]),
        (String) v[15]);
  }

  @SuppressWarnings("unchecked")
  private static List<StructuredSkill> castSkills(Object o) {
    return (List<StructuredSkill>) o;
  }

  @SuppressWarnings("unchecked")
  private static List<LanguageProficiency> castLanguages(Object o) {
    return (List<LanguageProficiency>) o;
  }

  // ------------------------------------------------------------------ experience

  @Test
  void experienceDisjointAdjacentAndSingleMonth() {
    var calc = new ExperienceCalculator();
    var disjoint =
        calc.summarize(
            List.of(
                new ExperiencePeriod(YearMonth.of(2010, 1), YearMonth.of(2012, 12), null),
                new ExperiencePeriod(YearMonth.of(2015, 1), YearMonth.of(2016, 12), null)),
            NOW);
    assertThat(disjoint.summary().orElseThrow().totalYears()).isEqualTo(5);
    var adjacent =
        calc.summarize(
            List.of(
                new ExperiencePeriod(YearMonth.of(2018, 1), YearMonth.of(2018, 12), null),
                new ExperiencePeriod(YearMonth.of(2019, 1), YearMonth.of(2019, 12), null)),
            NOW);
    assertThat(adjacent.summary().orElseThrow().totalYears()).isEqualTo(2);
    var oneMonth =
        calc.summarize(
            List.of(new ExperiencePeriod(YearMonth.of(2020, 5), YearMonth.of(2020, 5), null)), NOW);
    assertThat(oneMonth.summary().orElseThrow().totalYears()).isZero();
    assertThat(oneMonth.invalid()).isEmpty();
    var twelve =
        calc.summarize(
            List.of(new ExperiencePeriod(YearMonth.of(2020, 1), YearMonth.of(2020, 12), null)),
            NOW);
    assertThat(twelve.summary().orElseThrow().totalYears()).isEqualTo(1);
  }

  @Test
  void experienceByOccupationIsSeparateAndNeverAboveTheTotal() {
    var o1 = new OccupationCode("O1");
    var o2 = new OccupationCode("O2");
    var s =
        new ExperienceCalculator()
            .summarize(
                List.of(
                    new ExperiencePeriod(YearMonth.of(2010, 1), YearMonth.of(2012, 12), o1),
                    new ExperiencePeriod(YearMonth.of(2013, 1), YearMonth.of(2013, 12), o2),
                    new ExperiencePeriod(YearMonth.of(2013, 1), YearMonth.of(2013, 12), null)),
                NOW)
            .summary()
            .orElseThrow();
    assertThat(s.totalYears()).isEqualTo(4);
    assertThat(s.yearsByOccupation()).containsEntry(o1, 3).containsEntry(o2, 1).hasSize(2);
  }

  @Test
  void experienceSummaryBounds() {
    var o = new OccupationCode("O1");
    assertThat(new ExperienceSummary(0, Map.of(o, 0)).totalYears()).isZero();
    assertThat(new ExperienceSummary(3, Map.of(o, 3)).yearsByOccupation()).containsEntry(o, 3);
    assertThatThrownBy(() -> new ExperienceSummary(-1, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ExperienceSummary(3, Map.of(o, 4)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ExperienceSummary(3, Map.of(o, -1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ------------------------------------------------------------------ small value objects

  @Test
  void skillMentionLength() {
    assertThat(SkillMention.isValidText("x".repeat(200))).isTrue();
    assertThat(SkillMention.isValidText("x".repeat(201))).isFalse();
    assertThat(SkillMention.isValidText(" ")).isFalse();
    assertThat(SkillMention.isValidText(null)).isFalse();
    assertThat(SkillMention.isValidText("x")).isTrue();
    assertThatThrownBy(() -> new SkillMention("x".repeat(201), Language.EN, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new SkillMention("x", Language.EN, -1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new SkillMention("x", Language.EN, 0).position()).isZero();
  }

  @Test
  void languageProficiencyNeedsALevel() {
    assertThatThrownBy(() -> new LanguageProficiency(Language.EN, " "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new LanguageProficiency(Language.EN, "B2").levelCode()).isEqualTo("B2");
  }

  @Test
  void duplicateAndWrongSideSkills() {
    var dupe =
        SeekerMatchingProfile.of(
            Set.of(
                new WeightedSkill(new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.HARD),
                new WeightedSkill(new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.SOFT)),
            null,
            Set.of(),
            null,
            Set.of(),
            null,
            Set.of(),
            Set.of());
    assertThat(dupe.error().code()).isEqualTo("CV_JOB_ANALYSIS_DUPLICATE_SKILL");
    var ok =
        SeekerMatchingProfile.of(
            Set.of(
                new WeightedSkill(new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.HARD),
                new WeightedSkill(new SkillCode("S2"), SkillImportance.SECONDARY, SkillType.HARD)),
            null,
            Set.of(),
            null,
            Set.of(),
            null,
            Set.of(),
            Set.of());
    assertThat(ok.value().normalizedSkills()).hasSize(2);
  }

  // ------------------------------------------------------------------ normalizer

  private static SkillInfo info(String code, String en, String... synonyms) {
    return new SkillInfo(
        new SkillCode(code),
        CodeStatus.ACTIVE,
        SkillType.HARD,
        new LocalizedText("ar-" + code, en),
        Map.of(Language.EN, List.of(synonyms), Language.AR, List.of()));
  }

  private static SkillNormalizer normalizer(StubTaxonomy t) {
    return new SkillNormalizer(t, new TextSimilarity());
  }

  @Test
  void fuzzyPrefersTheHigherSimilarityWhateverTheOrder() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S1", "abxxxxxxxx"), info("S2", "abcdefghij"));
    var r = normalizer(t).normalize(new SkillMention("abcdefghix", Language.EN, 0)).orElseThrow();
    assertThat(r.code()).isEqualTo(new SkillCode("S2"));
    assertThat(r.confidence().value()).isEqualTo(79);
    t.candidates = List.of(info("S2", "abcdefghij"), info("S1", "abxxxxxxxx"));
    assertThat(
            normalizer(t)
                .normalize(new SkillMention("abcdefghix", Language.EN, 0))
                .orElseThrow()
                .code())
        .isEqualTo(new SkillCode("S2"));
  }

  @Test
  void fuzzyTiesGoToTheSmallerCode() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S9", "abcdefghij"), info("S3", "abcdefghij"));
    assertThat(
            normalizer(t)
                .normalize(new SkillMention("abcdefghix", Language.EN, 0))
                .orElseThrow()
                .code())
        .isEqualTo(new SkillCode("S3"));
  }

  @Test
  void fuzzyUsesTheBestOfLabelAndSynonyms() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S1", "Zzzzzz", "abcdefghij"));
    var r = normalizer(t).normalize(new SkillMention("abcdefghix", Language.EN, 0)).orElseThrow();
    assertThat(r.kind()).isEqualTo(MatchKind.FUZZY);
    assertThat(normalizer(t).normalize(new SkillMention("qqqqqqqqqq", Language.EN, 0))).isEmpty();
  }

  @Test
  void fuzzyBelowTheCapKeepsItsScore() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S1", "abcdefgh"));
    // similarity 62 (3 of 8 characters differ)
    var r = normalizer(t).normalize(new SkillMention("abcdexyz", Language.EN, 0)).orElseThrow();
    assertThat(r.confidence().value())
        .isEqualTo(new TextSimilarity().similarity("abcdexyz", "abcdefgh"));
    assertThat(r.confidence().value()).isLessThan(79);
  }

  @Test
  void aRetiredFuzzyCandidateIsSkipped() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates =
        List.of(
            new SkillInfo(
                new SkillCode("S1"),
                CodeStatus.RETIRED,
                SkillType.HARD,
                new LocalizedText("a", "abcdefghij"),
                Map.of()));
    assertThat(normalizer(t).normalize(new SkillMention("abcdefghij", Language.EN, 0))).isEmpty();
  }

  @Test
  void normalizeAllKeepsOnlyTheMatched() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "ar-1", "One", CodeStatus.ACTIVE);
    t.candidates = List.of();
    var all =
        normalizer(t)
            .normalizeAll(
                List.of(
                    new SkillMention("One", Language.EN, 0),
                    new SkillMention("None", Language.EN, 1)));
    assertThat(all).hasSize(1);
    assertThat(all.get(0).code()).isEqualTo(new SkillCode("S1"));
  }

  @Test
  void aHigherBandBeatsALowerOneAcrossCodes() {
    // S1 matches by synonym (90), S2 by label (100): label wins whatever the code order
    StubTaxonomy t =
        new StubTaxonomy()
            .skill("S1", "ar-1", "Other", CodeStatus.ACTIVE, "Same")
            .skill("S2", "ar-2", "Same", CodeStatus.ACTIVE);
    var r = normalizer(t).normalize(new SkillMention("Same", Language.EN, 0)).orElseThrow();
    assertThat(r.code()).isEqualTo(new SkillCode("S2"));
    assertThat(r.kind()).isEqualTo(MatchKind.EXACT_LABEL);
  }

  // ------------------------------------------------------------------ job analyzer

  private static JobPostingAnalyzer analyzer(StubTaxonomy t, ScriptedLanguageModel lm) {
    return new JobPostingAnalyzer(
        lm, new SkillNormalizer(t, new TextSimilarity()), t, new TextSimilarity());
  }

  private static final class CountingModel extends ScriptedLanguageModel {
    int calls;

    @Override
    public Result<org.jobsite.cvjobanalysis.domain.port.LanguageAnalysis> analyze(
        String text, Language hint) {
      calls++;
      return super.analyze(text, hint);
    }
  }

  @Test
  void aBlankSummaryDoesNotReachTheModel() {
    CountingModel lm = new CountingModel();
    analyzer(new StubTaxonomy(), lm)
        .analyze("T", Language.EN, "  ", Language.EN, ConfidencePolicy.defaultPolicy());
    analyzer(new StubTaxonomy(), lm)
        .analyze("T", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy());
    assertThat(lm.calls).isZero();
    analyzer(new StubTaxonomy(), lm)
        .analyze("T", Language.EN, "text", Language.EN, ConfidencePolicy.defaultPolicy());
    assertThat(lm.calls).isEqualTo(1);
  }

  @Test
  void mentionLanguageIsTheDominantOneElseTheHint() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "اكسل", "Excel", CodeStatus.ACTIVE);
    ScriptedLanguageModel lm = new ScriptedLanguageModel().mention(FieldSection.SKILL, "اكسل", 85);
    lm.dominant = null;
    var viaHint =
        analyzer(t, lm)
            .analyze("T", Language.AR, "x", Language.AR, ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(viaHint.skills()).hasSize(1);
    lm.dominant = Language.AR;
    var viaDominant =
        analyzer(t, lm)
            .analyze("T", Language.EN, "x", Language.EN, ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(viaDominant.skills()).hasSize(1);
    ScriptedLanguageModel nullHint =
        new ScriptedLanguageModel().mention(FieldSection.SKILL, "Excel", 85);
    var defaultEn =
        analyzer(t, nullHint)
            .analyze("T", null, "x", null, ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(defaultEn.skills()).hasSize(1);
  }

  @Test
  void onlyValidSkillMentionsCount() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "ar-1", "Excel", CodeStatus.ACTIVE);
    ScriptedLanguageModel lm =
        new ScriptedLanguageModel()
            .mention(FieldSection.EDUCATION, "Excel", 99)
            .mention(FieldSection.SKILL, " ", 99)
            .mention(FieldSection.SKILL, "x".repeat(201), 99);
    assertThat(
            analyzer(t, lm)
                .analyze("T", Language.EN, "s", Language.EN, ConfidencePolicy.defaultPolicy())
                .value()
                .skills())
        .isEmpty();
  }

  @Test
  void theStrongerDuplicateMentionWins() {
    StubTaxonomy t =
        new StubTaxonomy().skill("S1", "ar-1", "Excel", CodeStatus.ACTIVE, "Spreadsheet");
    ScriptedLanguageModel lm =
        new ScriptedLanguageModel()
            .mention(FieldSection.SKILL, "Spreadsheet", 99)
            .mention(FieldSection.SKILL, "Excel", 99);
    var skills =
        analyzer(t, lm)
            .analyze("T", Language.EN, "s", Language.EN, ConfidencePolicy.defaultPolicy())
            .value()
            .skills();
    assertThat(skills).hasSize(1);
    assertThat(skills.iterator().next().confidence().value()).isEqualTo(100);
  }

  @Test
  void thresholdBoundaryDropsLowSkills() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "ar-1", "Excel", CodeStatus.ACTIVE);
    ScriptedLanguageModel lm = new ScriptedLanguageModel().mention(FieldSection.SKILL, "Excel", 85);
    // exact label gives 100 (the parser score of a job summary is not used)
    assertThat(
            analyzer(t, lm)
                .analyze("T", Language.EN, "s", Language.EN, new ConfidencePolicy(100))
                .value()
                .skills())
        .hasSize(1);
    StubTaxonomy synonym =
        new StubTaxonomy().skill("S1", "ar-1", "Other", CodeStatus.ACTIVE, "Excel");
    assertThat(
            analyzer(synonym, lm)
                .analyze("T", Language.EN, "s", Language.EN, new ConfidencePolicy(90))
                .value()
                .skills())
        .hasSize(1);
    assertThat(
            analyzer(synonym, lm)
                .analyze("T", Language.EN, "s", Language.EN, new ConfidencePolicy(91))
                .value()
                .skills())
        .isEmpty();
  }

  @Test
  void occupationNeedsNinetyAndAnActiveCode() {
    StubTaxonomy t = new StubTaxonomy().occupation("O9", "ar", "abcdefghij");
    var lm = new ScriptedLanguageModel();
    var p = ConfidencePolicy.defaultPolicy();
    assertThat(
            analyzer(t, lm)
                .analyze("abcdefghix", Language.EN, null, Language.EN, p)
                .value()
                .occupation())
        .contains(new OccupationCode("O9"));
    assertThat(
            analyzer(t, lm)
                .analyze("abcdefghxx", Language.EN, null, Language.EN, p)
                .value()
                .occupation())
        .isEmpty();
    assertThat(analyzer(t, lm).analyze(" ", Language.EN, null, Language.EN, p).value().occupation())
        .isEmpty();
    assertThat(
            analyzer(t, lm).analyze(null, Language.EN, null, Language.EN, p).value().occupation())
        .isEmpty();
    assertThat(analyzer(t, lm).analyze("abcdefghij", null, null, null, p).value().occupation())
        .isPresent();
  }

  @Test
  void occupationTiesAndBestScore() {
    StubTaxonomy t =
        new StubTaxonomy()
            .occupation("O9", "ar9", "abcdefghij")
            .occupation("O3", "ar3", "abcdefghij");
    var r =
        analyzer(t, new ScriptedLanguageModel())
            .analyze(
                "abcdefghij", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy());
    assertThat(r.value().occupation()).contains(new OccupationCode("O3"));
    StubTaxonomy better =
        new StubTaxonomy()
            .occupation("O1", "a1", "abcdefghxx")
            .occupation("O2", "a2", "abcdefghij");
    assertThat(
            analyzer(better, new ScriptedLanguageModel())
                .analyze(
                    "abcdefghij", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy())
                .value()
                .occupation())
        .contains(new OccupationCode("O2"));
  }

  @Test
  void occupationSynonymsCount() {
    StubTaxonomy t = new StubTaxonomy().occupation("O1", "ar1", "Something else", "Bookkeeper");
    assertThat(
            analyzer(t, new ScriptedLanguageModel())
                .analyze(
                    "Bookkeeper", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy())
                .value()
                .occupation())
        .contains(new OccupationCode("O1"));
  }

  @Test
  void experienceTextForms() {
    var a = analyzer(new StubTaxonomy(), new ScriptedLanguageModel());
    var p = ConfidencePolicy.defaultPolicy();
    assertThat(a.explicitExperience("3-3 years")).contains(new ExperienceRange(3, 3));
    assertThat(a.explicitExperience("5-3 years")).contains(new ExperienceRange(3, null));
    assertThat(a.explicitExperience("\u0660-\u0669 years")).contains(new ExperienceRange(0, 9));
    assertThat(a.explicitExperience("\u06F0-\u06F9 years")).contains(new ExperienceRange(0, 9));
    assertThat(a.explicitExperience("  ")).isEmpty();
    assertThat(a.explicitExperience(null)).isEmpty();
    assertThat(a.explicitExperience("experience preferred")).isEmpty();
    var fromTitle = a.analyze("Cook, 2 years", Language.EN, "no number", Language.EN, p).value();
    assertThat(fromTitle.experience()).contains(new ExperienceRange(2, null));
    var summaryFirst = a.analyze("Cook, 2 years", Language.EN, "4-6 years", Language.EN, p).value();
    assertThat(summaryFirst.experience()).contains(new ExperienceRange(4, 6));
  }

  // ------------------------------------------------------------------ query understanding

  private static QueryUnderstanding understanding(
      StubTaxonomy t, org.jobsite.cvjobanalysis.domain.port.Translator tr) {
    return new QueryUnderstanding(
        new SkillNormalizer(t, new TextSimilarity()), t, tr, new TextSimilarity());
  }

  @Test
  void skillQueryExpandsToLabelsAndSynonymsInBothLanguages() {
    StubTaxonomy t =
        new StubTaxonomy().skill("S1", "اكسل", "Excel", CodeStatus.ACTIVE, "Spreadsheet");
    var q =
        understanding(t, (x, f, to) -> Result.success("جدول")).expand("Excel", Language.EN).value();
    assertThat(q.skillCodes()).containsExactly(new SkillCode("S1"));
    assertThat(q.terms())
        .containsExactly(
            new QueryTerm("Excel", Language.EN, TermOrigin.EXACT, 1.0),
            new QueryTerm("Spreadsheet", Language.EN, TermOrigin.SYNONYM, 0.7),
            new QueryTerm("اكسل", Language.AR, TermOrigin.TRANSLATION, 0.7),
            new QueryTerm("جدول", Language.AR, TermOrigin.TRANSLATION, 0.7));
    assertThat(q.taxonomyVersion().value()).isEqualTo(3);
    assertThat(q.language()).isEqualTo(Language.EN);
    assertThat(q.originalText()).isEqualTo("Excel");
  }

  @Test
  void otherLanguageSynonymsAreTranslations() {
    StubTaxonomy t = new StubTaxonomy();
    t.skills.put(
        new SkillCode("S1"),
        new SkillInfo(
            new SkillCode("S1"),
            CodeStatus.ACTIVE,
            SkillType.HARD,
            new LocalizedText("اكسل", "Excel"),
            Map.of(Language.EN, List.of(), Language.AR, List.of("جداول"))));
    var q = understanding(t, (x, f, to) -> Result.success(x)).expand("Excel", Language.EN).value();
    assertThat(q.terms())
        .contains(new QueryTerm("جداول", Language.AR, TermOrigin.TRANSLATION, 0.7));
  }

  @Test
  void crossLanguageMatchCountsButFuzzyDoesNot() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "اكسل", "Excel", CodeStatus.ACTIVE);
    t.candidates = List.of();
    var cross =
        understanding(t, (x, f, to) -> Result.success(x)).expand("اكسل", Language.EN).value();
    assertThat(cross.skillCodes()).containsExactly(new SkillCode("S1"));
    StubTaxonomy fuzzy = new StubTaxonomy();
    fuzzy.candidates = List.of(info("S2", "abcdefghij"));
    var none =
        understanding(fuzzy, (x, f, to) -> Result.success(x))
            .expand("abcdefghix", Language.EN)
            .value();
    assertThat(none.skillCodes()).isEmpty();
    assertThat(none.terms()).hasSize(1);
  }

  @Test
  void occupationNeedsEightyAndExpandsBothWays() {
    StubTaxonomy t = new StubTaxonomy();
    t.occupations.put(
        new OccupationCode("O1"),
        new org.jobsite.cvjobanalysis.domain.port.OccupationInfo(
            new OccupationCode("O1"),
            CodeStatus.ACTIVE,
            new LocalizedText("محاسب", "abcde"),
            Map.of(Language.EN, List.of("acct"), Language.AR, List.of("مراجع"))));
    var tr = (org.jobsite.cvjobanalysis.domain.port.Translator) (x, f, to) -> Result.success(x);
    var hit = understanding(t, tr).expand("abcdx", Language.EN).value();
    assertThat(hit.occupationCodes()).containsExactly(new OccupationCode("O1"));
    assertThat(hit.terms())
        .contains(
            new QueryTerm("abcde", Language.EN, TermOrigin.SYNONYM, 0.7),
            new QueryTerm("acct", Language.EN, TermOrigin.SYNONYM, 0.7),
            new QueryTerm("محاسب", Language.AR, TermOrigin.TRANSLATION, 0.7),
            new QueryTerm("مراجع", Language.AR, TermOrigin.TRANSLATION, 0.7));
    var miss = understanding(t, tr).expand("abcxx", Language.EN).value();
    assertThat(miss.occupationCodes()).isEmpty();
    var viaSynonym = understanding(t, tr).expand("acct", Language.EN).value();
    assertThat(viaSynonym.occupationCodes()).hasSize(1);
  }

  @Test
  void queryIsStrippedAndTheTranslationIsNotRepeated() {
    StubTaxonomy t = new StubTaxonomy();
    var same =
        understanding(t, (x, f, to) -> Result.success(" " + x + " "))
            .expand("  word  ", Language.EN)
            .value();
    assertThat(same.originalText()).isEqualTo("word");
    assertThat(same.terms()).hasSize(1);
    var blank =
        understanding(t, (x, f, to) -> Result.success("  ")).expand("word", Language.EN).value();
    assertThat(blank.terms()).hasSize(1);
    var nul =
        understanding(t, (x, f, to) -> Result.success(null)).expand("word", Language.EN).value();
    assertThat(nul.terms()).hasSize(1);
    assertThat(nul.degraded()).isFalse();
    var different =
        understanding(t, (x, f, to) -> Result.success("كلمة")).expand("word", Language.EN).value();
    assertThat(different.terms()).hasSize(2);
    assertThat(
            understanding(t, (x, f, to) -> Result.success(x)).expand(null, Language.EN).isFailure())
        .isTrue();
  }

  @Test
  void twentyTermsAtMost() {
    StubTaxonomy t = new StubTaxonomy();
    String[] syn = new String[40];
    for (int i = 0; i < 40; i++) {
      syn[i] = "term" + i;
    }
    t.occupation("O2", "اسم", "term0", syn);
    var q =
        understanding(t, (x, f, to) -> Result.success("ترجمة"))
            .expand("term0", Language.EN)
            .value();
    assertThat(q.terms()).hasSize(20);
    assertThat(q.terms().get(0).origin()).isEqualTo(TermOrigin.EXACT);
  }

  // ------------------------------------------------------------------ resume parser and builder

  @Test
  void parserKeepsValuesUpToTheCapAndClampsConfidence() {
    ScriptedLanguageModel lm =
        new ScriptedLanguageModel()
            .mention(FieldSection.PERSONAL, "x".repeat(2000), 150)
            .mention(FieldSection.PERSONAL, "x".repeat(2001), 50)
            .mention(FieldSection.PERSONAL, "  ", 50)
            .mention(FieldSection.PERSONAL, "low", -5);
    var out = new ResumeParser(lm).parse(new ExtractedText("cv", null)).value();
    assertThat(out.fields()).hasSize(2);
    assertThat(out.fields().get(0).parserConfidence().value()).isEqualTo(100);
    assertThat(out.fields().get(1).parserConfidence().value()).isZero();
  }

  @Test
  void seekerEducationAndPrimarySkillRules() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "ar-1", "One", CodeStatus.ACTIVE);
    t.education.put(
        "BACHELOR", new org.jobsite.buildingblocks.sharedkernel.EducationLevel("BACHELOR", 3));
    t.education.put(
        "DIPLOMA", new org.jobsite.buildingblocks.sharedkernel.EducationLevel("DIPLOMA", 2));
    var b =
        new ProfileBuilder(
            t,
            new ExperienceCalculator(),
            new org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy());
    var data =
        new ConfirmedSeekerData(
            new org.jobsite.buildingblocks.sharedkernel.JobSeekerId(UUID.randomUUID()),
            true,
            1,
            List.of(
                new org.jobsite.cvjobanalysis.domain.port.SeekerSkill(
                    new SkillCode("S1"), SkillImportance.SECONDARY, SkillType.HARD),
                new org.jobsite.cvjobanalysis.domain.port.SeekerSkill(
                    new SkillCode("S1"), SkillImportance.PRIMARY, SkillType.HARD),
                new org.jobsite.cvjobanalysis.domain.port.SeekerSkill(
                    new SkillCode("S1"), SkillImportance.SECONDARY, SkillType.HARD)),
            List.of("BACHELOR", "DIPLOMA", "MYSTERY"),
            List.of(),
            List.of(),
            null,
            null);
    var built = b.buildSeekerProfile(data, NOW).value();
    assertThat(built.profile().normalizedSkills())
        .singleElement()
        .satisfies(s -> assertThat(s.importance()).isEqualTo(SkillImportance.PRIMARY));
    assertThat(built.profile().educationLevel().code()).isEqualTo("BACHELOR");
    assertThat(built.excluded()).extracting(e -> e.value()).containsExactly("MYSTERY");
    var reverse =
        new ConfirmedSeekerData(
            data.id(),
            true,
            1,
            List.of(),
            List.of("DIPLOMA", "BACHELOR"),
            List.of(),
            List.of(),
            null,
            null);
    assertThat(b.buildSeekerProfile(reverse, NOW).value().profile().educationLevel().code())
        .isEqualTo("BACHELOR");
  }

  @Test
  void seekerSalaryAndLocationsAndUnknownCodes() {
    StubTaxonomy t = new StubTaxonomy();
    t.training.put(
        new org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode("T1"), CodeStatus.ACTIVE);
    t.occupation("O1", "ar", "One");
    var b =
        new ProfileBuilder(
            t,
            new ExperienceCalculator(),
            new org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy());
    var onlyMax =
        new SeekerPreferences(
            List.of(new Location("RAMALLAH", null)),
            null,
            BigDecimal.TEN,
            Currency.getInstance("ILS"),
            Set.of());
    var data =
        new ConfirmedSeekerData(
            new org.jobsite.buildingblocks.sharedkernel.JobSeekerId(UUID.randomUUID()),
            true,
            1,
            List.of(),
            List.of(),
            List.of(
                new org.jobsite.cvjobanalysis.domain.port.TrainingRef(
                    new org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode("T1"), "t"),
                new org.jobsite.cvjobanalysis.domain.port.TrainingRef(
                    new org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode("T2"), "u")),
            List.of(
                new ExperiencePeriod(
                    YearMonth.of(2020, 1), YearMonth.of(2021, 12), new OccupationCode("O1")),
                new ExperiencePeriod(
                    YearMonth.of(2020, 1), YearMonth.of(2021, 12), new OccupationCode("O404"))),
            new Location("GAZA", null),
            onlyMax);
    var built = b.buildSeekerProfile(data, NOW).value();
    assertThat(built.profile().trainingPrograms()).hasSize(1);
    assertThat(built.profile().locations()).hasSize(2);
    assertThat(built.profile().salaryExpectation().max()).isEqualByComparingTo("10");
    assertThat(built.profile().experience().yearsByOccupation())
        .containsOnlyKeys(new OccupationCode("O1"));
    assertThat(built.excluded()).extracting(e -> e.value()).containsExactlyInAnyOrder("T2", "O404");
    var bad =
        new SeekerPreferences(
            List.of(), BigDecimal.TEN, BigDecimal.ONE, Currency.getInstance("ILS"), Set.of());
    var invalid =
        new ConfirmedSeekerData(
            data.id(), true, 1, List.of(), List.of(), List.of(), List.of(), null, bad);
    assertThat(b.buildSeekerProfile(invalid, NOW).isFailure()).isTrue();
  }

  @Test
  void jobProfileExclusionsAndStructuredRules() {
    StubTaxonomy t =
        new StubTaxonomy()
            .skill("S1", "ar-1", "One", CodeStatus.ACTIVE)
            .skill("S2", "ar-2", "Two", CodeStatus.ACTIVE);
    t.education.put(
        "BACHELOR", new org.jobsite.buildingblocks.sharedkernel.EducationLevel("BACHELOR", 3));
    t.occupation("O1", "ar", "One");
    var b =
        new ProfileBuilder(
            t,
            new ExperienceCalculator(),
            new org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy());
    PostingData d =
        posting(p ->
            new PostingData(
                p.id(),
                p.employerId(),
                p.source(),
                p.title(),
                p.titleLanguage(),
                p.summary(),
                p.summaryLanguage(),
                new OccupationCode("O404"),
                List.of(
                    new StructuredSkill(new SkillCode("S1"), SkillImportance.PREFERRED),
                    new StructuredSkill(new SkillCode("S1"), SkillImportance.REQUIRED),
                    new StructuredSkill(new SkillCode("NOPE"), SkillImportance.REQUIRED),
                    new StructuredSkill(new SkillCode("S2"), SkillImportance.PRIMARY)),
                "MYSTERY",
                new ExperienceRange(null, null),
                WorkArrangement.PHYSICAL,
                null,
                null,
                List.of(),
                "MALE"));
    var analysis =
        new JobDescriptionAnalysis(
            Set.of(),
            java.util.Optional.of(new OccupationCode("O1")),
            java.util.Optional.of(new ExperienceRange(2, null)));
    var built = b.buildJobProfile(d, analysis).value();
    assertThat(built.profile().requiredSkills())
        .containsExactly(
            new WeightedSkill(new SkillCode("S1"), SkillImportance.REQUIRED, SkillType.HARD));
    assertThat(built.profile().occupation()).isNull();
    assertThat(built.profile().educationLevel()).isNull();
    assertThat(built.profile().experienceRange()).isEqualTo(new ExperienceRange(2, null));
    assertThat(built.inferredFields())
        .containsExactly(org.jobsite.cvjobanalysis.domain.model.InferredField.EXPERIENCE_RANGE);
    assertThat(built.profile().genderRequirement())
        .isEqualTo(org.jobsite.cvjobanalysis.domain.model.GenderRequirement.MALE);
    assertThat(built.excluded())
        .extracting(e -> e.value())
        .containsExactlyInAnyOrder("NOPE", "S2", "O404", "MYSTERY");
    assertThat(built.inferredCodes()).isEmpty();
  }

  @Test
  void inferredSkillsAreReportedSorted() {
    StubTaxonomy t =
        new StubTaxonomy()
            .skill("S1", "ar-1", "One", CodeStatus.ACTIVE)
            .skill("S2", "ar-2", "Two", CodeStatus.ACTIVE);
    var b =
        new ProfileBuilder(
            t,
            new ExperienceCalculator(),
            new org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy());
    var inferred =
        Set.of(
            new org.jobsite.cvjobanalysis.domain.model.NormalizationResult(
                new SkillCode("S2"),
                new org.jobsite.cvjobanalysis.domain.model.ConfidenceScore(90),
                MatchKind.SYNONYM),
            new org.jobsite.cvjobanalysis.domain.model.NormalizationResult(
                new SkillCode("S1"),
                new org.jobsite.cvjobanalysis.domain.model.ConfidenceScore(90),
                MatchKind.SYNONYM));
    var built =
        b.buildJobProfile(
                posting(p -> with(p, 8, List.of())),
                new JobDescriptionAnalysis(
                    inferred, java.util.Optional.empty(), java.util.Optional.empty()))
            .value();
    assertThat(built.inferredCodes())
        .containsExactlyInAnyOrder(new SkillCode("S1"), new SkillCode("S2"));
    assertThat(built.profile().requiredSkills())
        .allMatch(s -> s.importance() == SkillImportance.PREFERRED);
  }
}
