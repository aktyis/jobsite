package org.jobsite.cvjobanalysis.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.MatchKind;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.policy.FieldConfidenceCombiner;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.junit.jupiter.api.Test;

class NormalizerAndSimilarityTest {

  private static SkillMention mention(String text, Language l) {
    return new SkillMention(text, l, 0);
  }

  private static SkillNormalizer normalizer(StubTaxonomy t) {
    return new SkillNormalizer(t, new TextSimilarity());
  }

  @Test
  void u18Bands() {
    StubTaxonomy t =
        new StubTaxonomy().skill("S1", "محاسبة", "Accounting", CodeStatus.ACTIVE, "Bookkeeping");
    SkillNormalizer n = normalizer(t);
    NormalizationResult exact = n.normalize(mention("accounting", Language.EN)).orElseThrow();
    assertThat(exact.code()).isEqualTo(new SkillCode("S1"));
    assertThat(exact.kind()).isEqualTo(MatchKind.EXACT_LABEL);
    assertThat(exact.confidence().value()).isEqualTo(100);
    NormalizationResult syn = n.normalize(mention("Bookkeeping", Language.EN)).orElseThrow();
    assertThat(syn.kind()).isEqualTo(MatchKind.SYNONYM);
    assertThat(syn.confidence().value()).isEqualTo(90);
    NormalizationResult cross = n.normalize(mention("محاسبة", Language.EN)).orElseThrow();
    assertThat(cross.kind()).isEqualTo(MatchKind.CROSS_LANGUAGE);
    assertThat(cross.confidence().value()).isEqualTo(80);
  }

  @Test
  void u19ArabicCanonicalization() {
    StubTaxonomy t = new StubTaxonomy().skill("S2", "إدارة", "Management", CodeStatus.ACTIVE);
    SkillNormalizer n = normalizer(t);
    assertThat(n.normalize(mention("ادارة", Language.AR)).orElseThrow().code())
        .isEqualTo(new SkillCode("S2"));
    assertThat(n.normalize(mention("إدَارَـة", Language.AR)).orElseThrow().code())
        .isEqualTo(new SkillCode("S2"));
  }

  @Test
  void u20TieLowestCode() {
    StubTaxonomy t =
        new StubTaxonomy()
            .skill("S9", "ar-S9", "Same", CodeStatus.ACTIVE)
            .skill("S3", "ar-S3", "Same", CodeStatus.ACTIVE);
    SkillNormalizer n = normalizer(t);
    assertThat(n.normalize(mention("same", Language.EN)).orElseThrow().code())
        .isEqualTo(new SkillCode("S3"));
    assertThat(n.normalize(mention("same", Language.EN)).orElseThrow().code())
        .isEqualTo(new SkillCode("S3"));
  }

  @Test
  void u21RetiredIsNotMatched() {
    StubTaxonomy t = new StubTaxonomy().skill("S4", "ar-S4", "Gone", CodeStatus.RETIRED);
    t.candidates = List.of();
    assertThat(normalizer(t).normalize(mention("Gone", Language.EN))).isEmpty();
  }

  private static SkillInfo info(String code, String en) {
    return new SkillInfo(
        new SkillCode(code),
        CodeStatus.ACTIVE,
        SkillType.HARD,
        new LocalizedText("ar-" + code, en),
        java.util.Map.of());
  }

  @Test
  void u22FuzzyCappedAt79AndFloor() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S5", "Excel"));
    NormalizationResult r = normalizer(t).normalize(mention("Excell", Language.EN)).orElseThrow();
    assertThat(r.code()).isEqualTo(new SkillCode("S5"));
    assertThat(r.kind()).isEqualTo(MatchKind.FUZZY);
    assertThat(r.confidence().value()).isLessThanOrEqualTo(79);
    assertThat(r.confidence().value()).isEqualTo(79);
    t.candidates = List.of(info("S6", "Welding"));
    assertThat(normalizer(t).normalize(mention("Excell", Language.EN))).isEmpty();
  }

  @Test
  void u22FuzzyFloor49And50() {
    StubTaxonomy t = new StubTaxonomy();
    t.candidates = List.of(info("S7", "abcd"));
    assertThat(new TextSimilarity().similarity("abcd", "abxx")).isEqualTo(50);
    assertThat(
            normalizer(t)
                .normalize(mention("abxx", Language.EN))
                .orElseThrow()
                .confidence()
                .value())
        .isEqualTo(50);
    assertThat(new TextSimilarity().similarity("abcd", "abxxy")).isLessThan(50);
    assertThat(normalizer(t).normalize(mention("abxxy", Language.EN))).isEmpty();
  }

  @Test
  void u23CombinerTakesMinimum() {
    FieldConfidenceCombiner c = new FieldConfidenceCombiner();
    NormalizationResult n80 =
        new NormalizationResult(new SkillCode("S1"), new ConfidenceScore(80), MatchKind.SYNONYM);
    NormalizationResult n100 =
        new NormalizationResult(
            new SkillCode("S1"), new ConfidenceScore(100), MatchKind.EXACT_LABEL);
    assertThat(c.combine(new ConfidenceScore(90), Optional.of(n80)).value()).isEqualTo(80);
    assertThat(c.combine(new ConfidenceScore(60), Optional.of(n100)).value()).isEqualTo(60);
    assertThat(c.combine(new ConfidenceScore(90), Optional.empty()).value()).isEqualTo(90);
  }

  @Test
  void u45Similarity() {
    TextSimilarity s = new TextSimilarity();
    assertThat(s.similarity("Excel", "excel")).isEqualTo(100);
    assertThat(s.similarity("Excell", "Excel")).isEqualTo(83);
    assertThat(s.similarity("", "x")).isZero();
    assertThat(s.similarity("إدارة", "ادارة")).isEqualTo(100);
  }
}
