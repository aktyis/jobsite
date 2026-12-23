package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ImportRejections;
import org.jobsite.taxonomy.application.command.ImportReport;
import org.jobsite.taxonomy.application.command.ProposeReferenceItemChangeCommand;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.command.ProposeSynonymChangeCommand;
import org.jobsite.taxonomy.application.query.ImportRowError;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * G-W1 (G-W1-BC02-RETIRED, G-W1-BC02-REPLACEDBY): a RETIRED item is final (AC-BC02-20, INV-BC02-04)
 * and a reference-item retire takes no {@code replacedBy} (AC-BC02-21). "Nothing proposed" is shown
 * by the following publish answering {@code TAXONOMY_CHANGE_SET_EMPTY}.
 */
@Tag("BC-02")
class RetiredItemFinalAcceptanceTest {

  private static final ReferenceListKey EDU = ReferenceListKey.EDUCATION_LEVEL;
  private static final String SKILL_HEADER =
      "code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref";
  private static final String REFERENCE_HEADER = "code,label_ar,label_en,order";

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private Result<ProposedChangeId> retire(TaxonomyItemType type, String code, String replacedBy) {
    return tax.bus.send(new ProposeRetireCommand(type, code, replacedBy, ADMIN));
  }

  /**
   * Published and then retired: skill S9 (synonym "weld"), occupation O9, training program T9,
   * {@code EDUCATION_LEVEL:DIPLOMA}, {@code GOVERNORATE:PS-GZA}; ACTIVE: S10, BACHELOR, MASTER.
   */
  private void givenRetiredItems() {
    tax.givenProposedSkill("S9", "لحام", "Welding", en("weld"));
    tax.givenProposedSkill("S10", "لحام قوسي", "Arc welding");
    assertSuccess(tax.proposeOccupation("O9", "لحام", "Welder", null));
    assertSuccess(tax.proposeTrainingProgram("T9", "دورة لحام", "Welding course", null));
    assertSuccess(tax.proposeReferenceItem(EDU, "DIPLOMA", "دبلوم", "Diploma", 1, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "BACHELOR", "بكالوريوس", "Bachelor", 2, Map.of()));
    assertSuccess(tax.proposeReferenceItem(EDU, "MASTER", "ماجستير", "Master", 3, Map.of()));
    assertSuccess(
        tax.proposeReferenceItem(
            ReferenceListKey.GOVERNORATE, "PS-GZA", "غزة", "Gaza", 13, Map.of("region", "GAZA")));
    tax.givenPublished();
    assertSuccess(retire(TaxonomyItemType.SKILL, "S9", null));
    assertSuccess(retire(TaxonomyItemType.OCCUPATION, "O9", null));
    assertSuccess(retire(TaxonomyItemType.TRAINING_PROGRAM, "T9", null));
    assertSuccess(retire(TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", null));
    assertSuccess(retire(TaxonomyItemType.REFERENCE_ITEM, "GOVERNORATE:PS-GZA", null));
    tax.givenPublished();
    tax.events.clear();
  }

  private record Rejected(Result<ImportReport> result, List<ImportRowError> rowErrors) {}

  private Rejected importCapturing(TaxonomyItemType type, ReferenceListKey key, String csv) {
    ImportRejections.Outcome<Result<ImportReport>> outcome =
        ImportRejections.capture(() -> tax.importCsv(type, key, csv, ADMIN));
    return new Rejected(outcome.result(), outcome.rowErrors());
  }

  private static List<String> codeAndError(List<ImportRowError> errors) {
    return errors.stream().map(e -> e.code() + ":" + e.errorCode()).toList();
  }

  // ------------------------------------------------------------------ AC-BC02-20

  @Test
  @DisplayName(
      "AC-BC02-20 INV-BC02-04 renaming a RETIRED skill, occupation or training program and changing a RETIRED skill's synonyms fail TAXONOMY_ITEM_ALREADY_RETIRED; nothing is proposed")
  void retiredItemsCannotBeRenamed() {
    givenRetiredItems();

    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.SKILL, "S9", "لحام جديد", "New welding", ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.OCCUPATION, "O9", "لحام جديد", "New welder", ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.TRAINING_PROGRAM, "T9", "دورة جديدة", "New course", ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(
        tax.bus.send(
            new ProposeSynonymChangeCommand(skill("S9"), List.of(en("welding work")), ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");

    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
    assertThat(tax.reader.findSkill(skill("S9")).orElseThrow().labelEn()).isEqualTo("Welding");
  }

  @Test
  @DisplayName(
      "AC-BC02-20 INV-BC02-04 a RETIRED reference item cannot be renamed, reordered or have its attributes changed (TAXONOMY_ITEM_ALREADY_RETIRED); nothing is proposed")
  void retiredReferenceItemsAreFinal() {
    givenRetiredItems();

    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.REFERENCE_ITEM,
                "EDUCATION_LEVEL:DIPLOMA",
                "دبلوم متوسط",
                "Associate diploma",
                ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(
        tax.bus.send(new ProposeReferenceItemChangeCommand(EDU, "DIPLOMA", 9, null, ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(
        tax.bus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE,
                "PS-GZA",
                null,
                Map.of("region", "WEST_BANK"),
                ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");

    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
    assertThat(tax.reader.referenceList(EDU, true).orElseThrow().items())
        .filteredOn(i -> i.code().equals("DIPLOMA"))
        .singleElement()
        .satisfies((ReferenceItemView d) -> {
          assertThat(d.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
          assertThat(d.order()).isEqualTo(1);
          assertThat(d.labelEn()).isEqualTo("Diploma");
        });
  }

  @Test
  @DisplayName(
      "AC-BC02-20 a SKILL CSV row renaming or changing the synonyms of a RETIRED skill is a row error TAXONOMY_ITEM_ALREADY_RETIRED; the file is rejected (TAXONOMY_CSV_INVALID) and nothing is proposed, not even the valid row")
  void csvRowOnRetiredSkill() {
    givenRetiredItems();

    Rejected rename =
        importCapturing(
            TaxonomyItemType.SKILL,
            null,
            SKILL_HEADER
                + "\nS10,لحام قوسي,Arc welding (MMA),HARD,,,"
                + "\nS9,لحام,Welding renamed,HARD,,weld,\n");
    Rejected synonyms =
        importCapturing(
            TaxonomyItemType.SKILL, null, SKILL_HEADER + "\nS9,لحام,Welding,HARD,,welding work,\n");

    assertFailure(rename.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(rename.rowErrors()))
        .containsExactly("S9:TAXONOMY_ITEM_ALREADY_RETIRED");
    assertThat(rename.rowErrors()).allSatisfy(e -> assertThat(e.row()).isPositive());
    assertFailure(synonyms.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(synonyms.rowErrors()))
        .containsExactly("S9:TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "AC-BC02-20 a reference-list CSV row renaming or reordering a RETIRED item is a row error TAXONOMY_ITEM_ALREADY_RETIRED; nothing is proposed")
  void csvRowOnRetiredReferenceItem() {
    givenRetiredItems();

    Rejected rename =
        importCapturing(
            TaxonomyItemType.REFERENCE_ITEM,
            EDU,
            REFERENCE_HEADER + "\nDIPLOMA,دبلوم,Associate diploma,1\n");
    Rejected reorder =
        importCapturing(
            TaxonomyItemType.REFERENCE_ITEM, EDU, REFERENCE_HEADER + "\nDIPLOMA,دبلوم,Diploma,9\n");

    assertFailure(rename.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(rename.rowErrors()))
        .containsExactly("DIPLOMA:TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(reorder.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(reorder.rowErrors()))
        .containsExactly("DIPLOMA:TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "AC-BC02-20 G-W1-ERRATA a GOVERNORATE CSV row changing the region of a RETIRED item is a row error TAXONOMY_ITEM_ALREADY_RETIRED; nothing is proposed")
  void csvAttributeRowOnRetiredReferenceItem() {
    givenRetiredItems();

    Rejected r =
        importCapturing(
            TaxonomyItemType.REFERENCE_ITEM,
            ReferenceListKey.GOVERNORATE,
            REFERENCE_HEADER + ",region\nPS-GZA,غزة,Gaza,13,WEST_BANK\n");

    assertFailure(r.result(), "TAXONOMY_CSV_INVALID");
    assertThat(codeAndError(r.rowErrors())).containsExactly("PS-GZA:TAXONOMY_ITEM_ALREADY_RETIRED");
    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  // ------------------------------------------------------------------ AC-BC02-21

  @Test
  @DisplayName(
      "AC-BC02-21 INV-BC02-04 retiring a reference item with any non-blank replacedBy (an ACTIVE item of the same list, its qualified code, an unknown code) fails TAXONOMY_REPLACEMENT_INVALID and proposes nothing")
  void referenceRetireRejectsReplacedBy() {
    givenRetiredItems();

    for (String replacedBy : List.of("MASTER", "EDUCATION_LEVEL:MASTER", "UNKNOWN")) {
      assertFailure(
          retire(TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", replacedBy),
          "TAXONOMY_REPLACEMENT_INVALID");
    }

    assertFailure(tax.publish(), "TAXONOMY_CHANGE_SET_EMPTY");
  }

  @Test
  @DisplayName(
      "AC-BC02-21 retiring a reference item with replacedBy null or blank succeeds and is published as RETIRED")
  void referenceRetireWithoutReplacedBy() {
    givenRetiredItems();

    assertSuccess(retire(TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:BACHELOR", null));
    assertSuccess(retire(TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:MASTER", " "));
    tax.givenPublished();

    assertThat(tax.reader.referenceList(EDU, false).orElseThrow().items()).isEmpty();
  }
}
