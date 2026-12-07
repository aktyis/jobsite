package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;

import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ImportRejections;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.query.ImportRowError;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill test T4 (build/reviews/BC-02.mutation.md): CSV row rules for existing codes and
 * per-type row errors (INV-12, AC-08, BC02-Q04). Row errors are read through {@link
 * ImportRejections} (Q-BC02-T01) and matched by item code and error code.
 */
@Tag("BC-02")
class CsvRowRulesMutationTest {

  private static final ReferenceListKey EDU = ReferenceListKey.EDUCATION_LEVEL;
  private static final String REFERENCE_HEADER = "code,label_ar,label_en,order";
  private static final String OCCUPATION_HEADER = "code,label_ar,label_en,parent_code,external_ref";
  private static final String SKILL_HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref";

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private record Rejected(Result<ImportReport> result, List<ImportRowError> rowErrors) {}

  private Rejected importCapturing(TaxonomyItemType type, ReferenceListKey key, String csv) {
    ImportRejections.Outcome<Result<ImportReport>> outcome =
        ImportRejections.capture(() -> tax.importCsv(type, key, csv, ADMIN));
    return new Rejected(outcome.result(), outcome.rowErrors());
  }

  private static List<String> codeAndError(List<ImportRowError> errors) {
    return errors.stream().map(e -> e.code() + ":" + e.errorCode()).toList();
  }

  private List<String> proposals() {
    return assertSuccess(tax.administration.currentChangeSet()).proposals().stream()
        .map((ProposedChangeView p) -> p.code() + ":" + p.changeType())
        .toList();
  }

  private void givenEducationLevelsPublished() {
    assertSuccess(tax.proposeReferenceItem(EDU, "SECONDARY", "ثانوي", "Secondary", 1, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "DIPLOMA", "دبلوم", "Diploma", 2, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "BACHELOR", "بكالوريوس", "Bachelor", 3, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "MASTER", "ماجستير", "Master", 4, Map.of()));
    tax.givenPublished();
  }

  @Test
  @DisplayName(
      "T4 AC-BC02-08 importing existing reference items: a new label or a new order proposes RENAMED, an unchanged row nothing")
  void referenceImportExistingCodes() {
    givenEducationLevelsPublished();
    String csv =
        REFERENCE_HEADER
            + "\nSECONDARY,ثانوي,Secondary school,1"
            + "\nDIPLOMA,دبلوم,Diploma,20"
            + "\nBACHELOR,بكالوريوس,Bachelor,3\n";

    ImportReport report =
        assertSuccess(tax.importCsv(TaxonomyItemType.REFERENCE_ITEM, EDU, csv, ADMIN));

    assertThat(report.proposed()).isEqualTo(2);
    assertThat(proposals())
        .containsExactlyInAnyOrder(
            "EDUCATION_LEVEL:SECONDARY:RENAMED", "EDUCATION_LEVEL:DIPLOMA:RENAMED");
    tax.givenPublished();
    List<ReferenceItemView> items = tax.reader.referenceList(EDU, false).orElseThrow().items();
    assertThat(items)
        .filteredOn(i -> i.code().equals("SECONDARY"))
        .singleElement()
        .satisfies(i -> assertThat(i.labelEn()).isEqualTo("Secondary school"));
    assertThat(items)
        .filteredOn(i -> i.code().equals("DIPLOMA"))
        .singleElement()
        .satisfies(i -> assertThat(i.order()).isEqualTo(20));
  }

  @Test
  @DisplayName(
      "T4 INV-BC02-12 a reference row changing label and order is TAXONOMY_CHANGE_CONFLICT, order=abc is TAXONOMY_ORDER_INVALID; nothing is proposed")
  void referenceImportRowErrors() {
    givenEducationLevelsPublished();
    String csv =
        REFERENCE_HEADER
            + "\nSECONDARY,ثانوي,Secondary school,30"
            + "\nMASTER,ماجستير,Master,4"
            + "\nPHD,دكتوراه,Doctorate,abc\n";

    Rejected r = importCapturing(TaxonomyItemType.REFERENCE_ITEM, EDU, csv);

    assertFailure(r.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(r.rowErrors()))
        .containsExactlyInAnyOrder(
            "SECONDARY:TAXONOMY_CHANGE_CONFLICT", "PHD:TAXONOMY_ORDER_INVALID");
    assertThat(r.rowErrors()).allSatisfy(e -> assertThat(e.row()).isPositive());
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "T4 AC-BC02-08 AC-BC02-16 a GOVERNORATE import with region=GAZA succeeds and the published item carries the region")
  void governorateImportStoresRegion() {
    String csv = REFERENCE_HEADER + ",region\nPS-GZA,غزة,Gaza,13,GAZA\n";

    assertSuccess(
        tax.importCsv(TaxonomyItemType.REFERENCE_ITEM, ReferenceListKey.GOVERNORATE, csv, ADMIN));
    tax.givenPublished();

    assertThat(tax.reader.referenceList(ReferenceListKey.GOVERNORATE, false).orElseThrow().items())
        .singleElement()
        .satisfies(i -> {
          assertThat(i.code()).isEqualTo("PS-GZA");
          assertThat(i.attributes()).containsExactlyEntriesOf(Map.of("region", "GAZA"));
        });
  }

  @Test
  @DisplayName(
      "T4 INV-BC02-12 OCCUPATION rows with a bad code, a blank label or a bad external_ref are row errors; nothing is proposed")
  void occupationRowErrors() {
    String csv =
        OCCUPATION_HEADER
            + "\nisco:7,الحرفيون,Craft workers,,"
            + "\nbad code!,عمال,Workers,,"
            + "\nisco:8,,Operators,,"
            + "\nisco:9,عمال,Elementary,,ftp://example.org/isco/9\n";

    Rejected r = importCapturing(TaxonomyItemType.OCCUPATION, null, csv);

    assertFailure(r.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(r.rowErrors()))
        .containsExactlyInAnyOrder(
            "bad code!:TAXONOMY_INVALID_CODE",
            "isco:8:TAXONOMY_LABEL_REQUIRED",
            "isco:9:COMMON_VALIDATION_FAILED");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "T4 INV-BC02-12 a SKILL row with skill_type=MEDIUM is a TAXONOMY_CSV_INVALID row error")
  void skillTypeInvalid() {
    String csv = SKILL_HEADER + "\nS-1,مهارة,Skill one,HARD,,,\nS-2,مهارة,Skill two,MEDIUM,,,\n";

    Rejected r = importCapturing(TaxonomyItemType.SKILL, null, csv);

    assertFailure(r.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(r.rowErrors())).containsExactly("S-2:TAXONOMY_CSV_INVALID");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "T4 INV-BC02-12 a SKILL row changing both label and synonyms of an existing skill is TAXONOMY_CHANGE_CONFLICT")
  void skillLabelAndSynonymsConflict() {
    tax.givenProposedSkill("S-1", "مهارة", "Skill one", en("first"));
    tax.givenPublished();
    String csv = SKILL_HEADER + "\nS-1,مهارة,Skill uno,HARD,,primary,\n";

    Rejected r = importCapturing(TaxonomyItemType.SKILL, null, csv);

    assertFailure(r.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(r.rowErrors())).containsExactly("S-1:TAXONOMY_CHANGE_CONFLICT");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }
}
