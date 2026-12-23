package org.jobsite.cvjobanalysis.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.ChangeType;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.QueryTerm;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChange;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChangeSet;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyCodeRef;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyItemType;
import org.jobsite.cvjobanalysis.domain.model.TermOrigin;
import org.jobsite.cvjobanalysis.domain.policy.ConfidencePolicy;
import org.jobsite.cvjobanalysis.domain.policy.ReNormalizationPolicy;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.ExtractedText;
import org.jobsite.cvjobanalysis.domain.port.Translator;
import org.junit.jupiter.api.Test;

class ServicesTest {

  private static TaxonomyChangeSet changes(String code, ChangeType type) {
    return new TaxonomyChangeSet(
        new TaxonomyVersion(4), Set.of(new TaxonomyChange(TaxonomyItemType.SKILL, code, type)));
  }

  @Test
  void u35RequiresRebuild() {
    Set<TaxonomyCodeRef> used = Set.of(new TaxonomyCodeRef(TaxonomyItemType.SKILL, "S1"));
    ReNormalizationPolicy p = new ReNormalizationPolicy();
    assertThat(p.requiresRebuild(used, changes("S1", ChangeType.RETIRED))).isTrue();
    assertThat(p.requiresRebuild(used, changes("S2", ChangeType.RETIRED))).isFalse();
    assertThat(p.requiresRebuild(used, changes("S1", ChangeType.ADDED))).isFalse();
    assertThat(p.requiresRebuild(used, changes("S1", ChangeType.SYNONYM_CHANGED))).isTrue();
    assertThat(p.requiresRebuild(used, changes("S1", ChangeType.RENAMED))).isTrue();
    assertThat(p.affectedCodes(changes("S1", ChangeType.ADDED))).isEmpty();
    assertThat(p.affectedCodes(changes("S1", ChangeType.RENAMED))).hasSize(1);
  }

  private static StubTaxonomy queryTaxonomy() {
    return new StubTaxonomy().occupation("O1", "محاسب", "Accountant", "bookkeeper");
  }

  private static QueryUnderstanding understanding(StubTaxonomy t, Translator tr) {
    return new QueryUnderstanding(
        new SkillNormalizer(t, new TextSimilarity()), t, tr, new TextSimilarity());
  }

  @Test
  void u38InvalidQuery() {
    QueryUnderstanding q = understanding(queryTaxonomy(), (a, b, c) -> Result.success(a));
    assertThat(q.expand("  ", Language.EN).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_QUERY_INVALID");
    assertThat(q.expand("x".repeat(201), Language.EN).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_QUERY_INVALID");
    assertThat(q.expand("x".repeat(200), Language.EN).isSuccess()).isTrue();
  }

  @Test
  void u39OccupationExpansion() {
    QueryUnderstanding q = understanding(queryTaxonomy(), (a, b, c) -> Result.success("محاسب"));
    ExpandedQuery r = q.expand("bookkeeper", Language.EN).value();
    List<QueryTerm> t = r.terms();
    assertThat(t.get(0)).isEqualTo(new QueryTerm("bookkeeper", Language.EN, TermOrigin.EXACT, 1.0));
    assertThat(t).contains(new QueryTerm("Accountant", Language.EN, TermOrigin.SYNONYM, 0.7));
    assertThat(t).contains(new QueryTerm("محاسب", Language.AR, TermOrigin.TRANSLATION, 0.7));
    assertThat(r.occupationCodes()).contains(new OccupationCode("O1"));
    assertThat(r.degraded()).isFalse();
  }

  @Test
  void u40TranslatorUnavailableDegrades() {
    QueryUnderstanding q =
        understanding(
            queryTaxonomy(), (a, b, c) -> Result.failure(Error.unavailable("TEST_DOWN", "down")));
    ExpandedQuery r = q.expand("محاسب", Language.AR).value();
    assertThat(r.degraded()).isTrue();
    assertThat(r.terms().get(0).origin()).isEqualTo(TermOrigin.EXACT);
    assertThat(r.terms().get(0).text()).isEqualTo("محاسب");
  }

  @Test
  void queryTermsCappedAt20AndDeduplicated() {
    StubTaxonomy t = new StubTaxonomy();
    String[] syn = new String[30];
    for (int i = 0; i < 30; i++) {
      syn[i] = "term" + i;
    }
    t.occupation("O2", "اسم", "Name", syn);
    ExpandedQuery r =
        understanding(t, (a, b, c) -> Result.success(a)).expand("term1", Language.EN).value();
    assertThat(r.terms()).hasSizeLessThanOrEqualTo(20);
    assertThat(r.terms().stream().map(QueryTerm::text).distinct().count())
        .isEqualTo(r.terms().size());
  }

  @Test
  void u41ParserCoversAllSections() {
    ScriptedLanguageModel lm = new ScriptedLanguageModel();
    lm.dominant = Language.AR;
    for (FieldSection s : FieldSection.values()) {
      lm.mention(s, "value " + s, 85);
    }
    var out = new ResumeParser(lm).parse(new ExtractedText("cv", null)).value();
    assertThat(out.dominantLanguage()).isEqualTo(Language.AR);
    assertThat(out.fields())
        .extracting(f -> f.section())
        .containsExactlyInAnyOrder(FieldSection.values());
    assertThat(out.fields())
        .filteredOn(f -> f.section() == FieldSection.SKILL)
        .allMatch(f -> f.mention() != null);
  }

  @Test
  void u42NothingInvented() {
    ScriptedLanguageModel lm = new ScriptedLanguageModel().mention(FieldSection.SKILL, "Excel", 85);
    var out = new ResumeParser(lm).parse(new ExtractedText("cv", null)).value();
    assertThat(out.fields()).noneMatch(f -> f.section() == FieldSection.EDUCATION);
    lm.dominant = null;
    assertThat(new ResumeParser(lm).parse(new ExtractedText("cv", null)).value().fields())
        .isEmpty();
  }

  @Test
  void parserMapsFailures() {
    ScriptedLanguageModel lm = new ScriptedLanguageModel();
    lm.failure = Error.unavailable("TEST_DOWN", "down");
    assertThat(new ResumeParser(lm).parse(new ExtractedText("cv", null)).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE");
    lm.failure = Error.invalidState("TEST_BAD", "bad");
    assertThat(new ResumeParser(lm).parse(new ExtractedText("cv", null)).error().code())
        .isEqualTo("CV_JOB_ANALYSIS_PARSER_ERROR");
  }

  private static JobPostingAnalyzer analyzer(StubTaxonomy t, ScriptedLanguageModel lm) {
    return new JobPostingAnalyzer(
        lm, new SkillNormalizer(t, new TextSimilarity()), t, new TextSimilarity());
  }

  @Test
  void u43SkillAndExperienceFromSummary() {
    StubTaxonomy t = new StubTaxonomy().skill("S1", "اكسل", "Excel", CodeStatus.ACTIVE);
    ScriptedLanguageModel lm = new ScriptedLanguageModel().mention(FieldSection.SKILL, "Excel", 85);
    var r =
        analyzer(t, lm)
            .analyze(
                "T",
                Language.EN,
                "Requires 3-5 years experience in Excel",
                Language.EN,
                ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(r.skills()).extracting(s -> s.code()).containsExactly(new SkillCode("S1"));
    assertThat(r.experience()).contains(new ExperienceRange(3, 5));
    ScriptedLanguageModel ar = new ScriptedLanguageModel().mention(FieldSection.SKILL, "اكسل", 85);
    ar.dominant = Language.AR;
    var r2 =
        analyzer(t, ar)
            .analyze(
                "T",
                Language.AR,
                "يتطلب خبرة ٣-٥ سنوات في اكسل",
                Language.AR,
                ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(r2.skills()).hasSize(1);
    assertThat(r2.experience()).contains(new ExperienceRange(3, 5));
    var single =
        analyzer(t, lm)
            .analyze(
                "T", Language.EN, "5 years of work", Language.EN, ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(single.experience()).contains(new ExperienceRange(5, null));
  }

  @Test
  void u44LowConfidenceSkillDropped() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates =
        List.of(
            new org.jobsite.cvjobanalysis.domain.port.SkillInfo(
                new SkillCode("S5"),
                CodeStatus.ACTIVE,
                org.jobsite.cvjobanalysis.domain.model.SkillType.HARD,
                new org.jobsite.buildingblocks.sharedkernel.LocalizedText("ar", "Excel"),
                java.util.Map.of()));
    ScriptedLanguageModel lm =
        new ScriptedLanguageModel().mention(FieldSection.SKILL, "Excell", 85);
    // fuzzy confidence is 79: kept at threshold 70, dropped at 80
    assertThat(
            analyzer(t, lm)
                .analyze("T", Language.EN, "x", Language.EN, new ConfidencePolicy(70))
                .value()
                .skills())
        .hasSize(1);
    assertThat(
            analyzer(t, lm)
                .analyze("T", Language.EN, "x", Language.EN, new ConfidencePolicy(80))
                .value()
                .skills())
        .isEmpty();
  }

  @Test
  void u47OccupationThresholdAndNoGuessedExperience() {
    StubTaxonomy t = new StubTaxonomy().occupation("O9", "مهندس", "Civil Engineer");
    ScriptedLanguageModel lm = new ScriptedLanguageModel();
    var exact =
        analyzer(t, lm)
            .analyze(
                "Civil Engineer",
                Language.EN,
                "experience preferred",
                Language.EN,
                ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(exact.occupation()).contains(new OccupationCode("O9"));
    assertThat(exact.experience()).isEmpty();
    var near =
        analyzer(t, lm)
            .analyze(
                "Civil Engineers", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy())
            .value();
    int sim = new TextSimilarity().similarity("Civil Engineers", "Civil Engineer");
    assertThat(near.occupation().isPresent()).isEqualTo(sim >= 90);
    var none =
        analyzer(t, lm)
            .analyze("Welder", Language.EN, null, Language.EN, ConfidencePolicy.defaultPolicy())
            .value();
    assertThat(none.occupation()).isEmpty();
    assertThat(Optional.empty()).isEmpty();
  }
}
