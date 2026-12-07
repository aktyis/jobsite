package org.jobsite.taxonomy.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.domain.model.Labels;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TextRules;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvDocument;
import org.jobsite.taxonomy.domain.service.CsvImportPlan;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvWriter;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Code review BC-02 S3 (externalRef), S4 (CSV formula injection), S6 (control characters). */
@Tag("BC-02")
class InputSafetyTest {

  private static final TaxonomyVersion V1 = new TaxonomyVersion(1);

  private final Fakes.Skills skills = new Fakes.Skills();
  private final Fakes.Occupations occupations = new Fakes.Occupations();
  private final Fakes.Programs programs = new Fakes.Programs();
  private final Fakes.Lists lists = new Fakes.Lists();
  private final ChangeProposer proposer = new ChangeProposer(skills, occupations, programs, lists);

  private static void failsWith(Result<?> r, String code) {
    assertThat(r.isFailure()).as("expected %s", code).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  private Result<?> addSkill(URI externalRef) {
    return proposer.addSkill("S1", "م", "S", SkillType.HARD, List.of(), externalRef, List.of());
  }

  // ------------------------------------------------------------------ S6

  @ParameterizedTest
  @ValueSource(strings = {"a\u0000b", "a\u0007b", "a\u007Fb", "a\u0085b", "a\nb"})
  void labelWithControlCharacterIsRejected(String bad) {
    failsWith(Labels.of(bad, "Welding"), TaxonomyErrors.LABEL_REQUIRED);
    failsWith(Labels.of("لحام", bad), TaxonomyErrors.LABEL_REQUIRED);
  }

  @Test
  void synonymWithNulIsRejected() {
    failsWith(LocalizedTerm.of(Language.EN, "ex\u0000cel"), TaxonomyErrors.LABEL_REQUIRED);
    assertThatThrownBy(() -> new LocalizedTerm(Language.EN, "ex\u0000cel"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void providerWithControlCharacterIsRejected() {
    failsWith(
        proposer.addTrainingProgram("TP-1", "م", "P", "Prov\u0000ider", List.of()),
        TaxonomyErrors.LABEL_REQUIRED);
    assertThat(proposer.addTrainingProgram("TP-1", "م", "P", "Provider", List.of()).isSuccess())
        .isTrue();
  }

  @Test
  void ordinaryTextHasNoControlCharacters() {
    assertThat(TextRules.hasControl("لحام كهربائي - Arc welding")).isFalse();
    assertThat(TextRules.hasControl(null)).isFalse();
  }

  // ------------------------------------------------------------------ S3

  @Test
  void externalRefIsOptional() {
    assertThat(addSkill(null).isSuccess()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"http://data.europa.eu/esco/skill/1", "https://example.org/x", "HTTPS://e.org/"})
  void httpExternalRefIsAccepted(String ok) {
    assertThat(addSkill(URI.create(ok)).isSuccess()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"javascript:alert(1)", "ftp://e.org/x", "/relative/path", "mailto:a@b"})
  void nonHttpExternalRefIsRejected(String bad) {
    failsWith(addSkill(URI.create(bad)), TaxonomyErrors.VALIDATION_FAILED);
  }

  @Test
  void externalRefLongerThanTheColumnIsRejected() {
    String base = "https://e.org/";
    URI exact = URI.create(base + "a".repeat(TextRules.MAX_EXTERNAL_REF_LENGTH - base.length()));
    URI over = URI.create(exact + "a");
    assertThat(addSkill(exact).isSuccess()).isTrue();
    failsWith(addSkill(over), TaxonomyErrors.VALIDATION_FAILED);
  }

  @Test
  void occupationExternalRefIsCheckedToo() {
    failsWith(
        proposer.addOccupation("O-1", "م", "O", null, URI.create("javascript:x"), List.of()),
        TaxonomyErrors.VALIDATION_FAILED);
  }

  @Test
  void csvRowWithJavascriptExternalRefIsARowError() {
    String csv =
        "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
            + "S1,م,S,HARD,,,javascript:alert(1)\n";
    CsvDocument doc = new TaxonomyCsvParser().parse(new StringReader(csv)).value();
    CsvImportPlan plan =
        new CsvImportPlanner(proposer, skills, occupations, programs, lists)
            .plan(TaxonomyItemType.SKILL, null, doc, List.of());
    assertThat(plan.valid()).isFalse();
    assertThat(plan.errors())
        .singleElement()
        .satisfies(e -> assertThat(e.errorCode()).isEqualTo(TaxonomyErrors.VALIDATION_FAILED));
  }

  // ------------------------------------------------------------------ S4

  private static String export(String labelEn, String... synonymsEn) {
    List<LocalizedTerm> terms =
        java.util.Arrays.stream(synonymsEn).map(t -> new LocalizedTerm(Language.EN, t)).toList();
    Skill s =
        Skill.add(
            new SkillCode("S1"), new LocalizedText("م", labelEn), SkillType.HARD, terms, null, V1);
    StringWriter out = new StringWriter();
    new TaxonomyCsvWriter().writeSkills(List.of(s), out);
    return out.toString();
  }

  @ParameterizedTest
  @ValueSource(strings = {"=HYPERLINK(\"http://x\")", "+cmd", "-2+3", "@SUM(A1)", "'quoted"})
  void formulaLikeCellIsExportedAsTextAndRoundTrips(String label) {
    String csv = export(label);

    String row = csv.lines().toList().get(1);
    String start = label.substring(0, 2);
    assertThat(row)
        .as("the cell starts with the guard")
        .contains("'" + start)
        .doesNotContain("," + start)
        .doesNotContain(",\"" + start);
    CsvDocument doc = new TaxonomyCsvParser().parse(new StringReader(csv)).value();
    assertThat(doc.records().get(0).get("label_en")).isEqualTo(label);
  }

  @Test
  void ordinaryCellIsExportedUnchanged() {
    String csv = export("Welding", "arc welding");
    assertThat(csv.lines().toList().get(1)).startsWith("S1,م,Welding,HARD,,arc welding,");
  }

  @Test
  void importKeepsALeadingQuoteThatGuardsNothing() {
    String csv =
        "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
            + "S1,م,'tis,HARD,,,\n";
    CsvDocument doc = new TaxonomyCsvParser().parse(new StringReader(csv)).value();
    assertThat(doc.records().get(0).get("label_en")).isEqualTo("'tis");
  }

  // ------------------------------------------------------------------ parser NITs

  @Test
  void duplicateHeaderIsInvalid() {
    failsWith(
        new TaxonomyCsvParser().parse(new StringReader("code,label_ar,code\nS1,م,S2\n")),
        TaxonomyErrors.CSV_INVALID);
  }

  @Test
  void exportStartsWithBomAndUsesCrlf() {
    String csv = export("Welding");
    assertThat(csv).startsWith("﻿code,");
    assertThat(csv).contains("\r\nS1,");
  }
}
