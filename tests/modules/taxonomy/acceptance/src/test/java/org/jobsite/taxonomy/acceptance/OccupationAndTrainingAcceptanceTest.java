package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.JOB_SEEKER;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeAddOccupationCommand;
import org.jobsite.taxonomy.application.command.ProposeAddTrainingProgramCommand;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — occupations and training programs (ProposeAddOccupation, ProposeAddTrainingProgram,
 * search, lookup, childrenOf; INV-06; AC-01, 02, 04, 12).
 */
@Tag("BC-02")
class OccupationAndTrainingAcceptanceTest {

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private static OccupationCode occ(String code) {
    return new OccupationCode(code);
  }

  private static TrainingProgramCode tp(String code) {
    return new TrainingProgramCode(code);
  }

  /** ISCO-like tree: 7 Craft workers → 72 Metal workers → 7212 Welders. */
  private void givenOccupationTreePublished() {
    assertSuccess(tax.proposeOccupation("isco:7", "الحرفيون", "Craft workers", null));
    assertSuccess(tax.proposeOccupation("isco:72", "عمال المعادن", "Metal workers", "isco:7"));
    assertSuccess(tax.proposeOccupation("isco:7212", "عمال اللحام", "Welders", "isco:72"));
    tax.givenPublished();
  }

  @Test
  @DisplayName(
      "AC-BC02-01 AC-BC02-07 ProposeAddOccupation and ProposeAddTrainingProgram are proposed as ADDED and invisible until published")
  void proposeOccupationAndTraining() {
    assertSuccess(tax.proposeOccupation("isco:7", "الحرفيون", "Craft workers", null));
    assertSuccess(tax.proposeTrainingProgram("TP-1", "دورة لحام", "Welding course", "VTC Nablus"));

    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals())
        .extracting(p -> p.itemType() + ":" + p.code() + ":" + p.changeType())
        .containsExactly("OCCUPATION:isco:7:ADDED", "TRAINING_PROGRAM:TP-1:ADDED");
    assertThat(tax.reader.findOccupation(occ("isco:7"))).isEmpty();
    assertThat(tax.reader.findTrainingProgram(tp("TP-1"))).isEmpty();
    assertThat(tax.reader.searchOccupations("craft", Language.EN, 10)).isEmpty();
    assertThat(tax.reader.searchTrainingPrograms("welding", Language.EN, 10)).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC02-01 occupation and training program proposals need a valid code and both labels")
  void occupationAndTrainingValidation() {
    assertFailure(tax.proposeOccupation("bad code!", "أ", "A", null), "TAXONOMY_INVALID_CODE");
    assertFailure(tax.proposeOccupation("isco:1", "", "A", null), "TAXONOMY_LABEL_REQUIRED");
    assertFailure(tax.proposeTrainingProgram("-x", "أ", "A", null), "TAXONOMY_INVALID_CODE");
    assertFailure(tax.proposeTrainingProgram("TP-1", "أ", " ", null), "TAXONOMY_LABEL_REQUIRED");
  }

  @Test
  @DisplayName(
      "AC-BC02-01 a published occupation or training code cannot be added again (TAXONOMY_CODE_ALREADY_EXISTS)")
  void duplicateCodes() {
    givenOccupationTreePublished();
    assertSuccess(tax.proposeTrainingProgram("TP-1", "دورة", "Course", null));
    tax.givenPublished();

    assertFailure(
        tax.proposeOccupation("isco:72", "عمال", "Workers", "isco:7"),
        "TAXONOMY_CODE_ALREADY_EXISTS");
    assertFailure(
        tax.proposeTrainingProgram("TP-1", "دورة", "Course", null), "TAXONOMY_CODE_ALREADY_EXISTS");
  }

  @Test
  @DisplayName(
      "AC-BC02-01 AC-BC02-05 publishing occupations and training programs applies them and reports ADDED")
  void publishOccupationAndTraining() {
    assertSuccess(tax.proposeOccupation("isco:7", "الحرفيون", "Craft workers", null));
    assertSuccess(tax.proposeTrainingProgram("TP-1", "دورة لحام", "Welding course", "VTC Nablus"));
    tax.events.clear();

    tax.givenPublished();

    OccupationView occupation = tax.reader.findOccupation(occ("isco:7")).orElseThrow();
    assertThat(occupation.labelAr()).isEqualTo("الحرفيون");
    assertThat(occupation.labelEn()).isEqualTo("Craft workers");
    assertThat(occupation.parent()).isNull();
    assertThat(occupation.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
    TrainingProgramView program = tax.reader.findTrainingProgram(tp("TP-1")).orElseThrow();
    assertThat(program.provider()).isEqualTo("VTC Nablus");
    assertThat(program.labelAr()).isEqualTo("دورة لحام");
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class).get(0).changes())
        .containsExactly(
            new TaxonomyChange(TaxonomyItemType.OCCUPATION, "isco:7", ChangeType.ADDED),
            new TaxonomyChange(TaxonomyItemType.TRAINING_PROGRAM, "TP-1", ChangeType.ADDED));
  }

  @Test
  @DisplayName(
      "AC-BC02-02 occupations are searchable by label in Arabic and English, results carry both labels")
  void searchOccupations() {
    givenOccupationTreePublished();

    assertThat(tax.reader.searchOccupations("لحام", Language.AR, 10))
        .singleElement()
        .satisfies(o -> {
          assertThat(o.code()).isEqualTo(occ("isco:7212"));
          assertThat(o.labelAr()).isEqualTo("عمال اللحام");
          assertThat(o.labelEn()).isEqualTo("Welders");
          assertThat(o.parent()).isEqualTo(occ("isco:72"));
        });
    assertThat(tax.reader.searchOccupations("metal", Language.EN, 10))
        .extracting(OccupationView::code)
        .containsExactly(occ("isco:72"));
  }

  @Test
  @DisplayName(
      "AC-BC02-02 training programs are searchable by label in Arabic and English (Arabic variants normalized)")
  void searchTrainingPrograms() {
    assertSuccess(
        tax.proposeTrainingProgram(
            "TP-1", "دورة إدارة المشاريع", "Project management course", null));
    assertSuccess(tax.proposeTrainingProgram("TP-2", "دورة لحام", "Welding course", null));
    tax.givenPublished();

    assertThat(tax.reader.searchTrainingPrograms("اداره", Language.AR, 10))
        .singleElement()
        .satisfies(t -> {
          assertThat(t.code()).isEqualTo(tp("TP-1"));
          assertThat(t.labelEn()).isEqualTo("Project management course");
          assertThat(t.labelAr()).isEqualTo("دورة إدارة المشاريع");
        });
    assertThat(tax.reader.searchTrainingPrograms("weld", Language.EN, 10))
        .extracting(TrainingProgramView::code)
        .containsExactly(tp("TP-2"));
  }

  @Test
  @DisplayName(
      "AC-BC02-02 childrenOf(null) returns the roots and childrenOf(code) the direct children")
  void childrenOf() {
    givenOccupationTreePublished();

    assertThat(tax.reader.childrenOf(null))
        .extracting(OccupationView::code)
        .containsExactly(occ("isco:7"));
    assertThat(tax.reader.childrenOf(occ("isco:7")))
        .extracting(OccupationView::code)
        .containsExactly(occ("isco:72"));
  }

  @Test
  @DisplayName(
      "AC-BC02-12 INV-BC02-06 an occupation whose parent is neither published nor in the draft fails TAXONOMY_PARENT_NOT_FOUND")
  void parentNotFound() {
    assertFailure(
        tax.proposeOccupation("isco:7212", "عمال اللحام", "Welders", "isco:72"),
        "TAXONOMY_PARENT_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC02-12 INV-BC02-06 a parent added earlier in the same draft is accepted")
  void parentInDraft() {
    assertSuccess(tax.proposeOccupation("isco:7", "الحرفيون", "Craft workers", null));

    assertSuccess(tax.proposeOccupation("isco:72", "عمال المعادن", "Metal workers", "isco:7"));
    tax.givenPublished();
    assertThat(tax.reader.findOccupation(occ("isco:72")).orElseThrow().parent())
        .isEqualTo(occ("isco:7"));
  }

  @Test
  @DisplayName(
      "AC-BC02-12 INV-BC02-06 an occupation that is its own parent is a cycle (TAXONOMY_HIERARCHY_CYCLE)")
  void selfParentIsCycle() {
    assertFailure(
        tax.proposeOccupation("isco:9", "عمال", "Workers", "isco:9"), "TAXONOMY_HIERARCHY_CYCLE");
  }

  @Test
  @DisplayName(
      "AC-BC02-04 a retired occupation is excluded from search and childrenOf but returned by lookup with replacedBy")
  void retiredOccupation() {
    givenOccupationTreePublished();
    assertSuccess(
        tax.proposeOccupation("isco:7213", "عمال الصفائح", "Sheet-metal workers", "isco:72"));
    tax.givenPublished();

    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.OCCUPATION, "isco:7212", "isco:7213", ADMIN)));
    tax.givenPublished();

    OccupationView retired = tax.reader.findOccupation(occ("isco:7212")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(occ("isco:7213"));
    assertThat(tax.reader.searchOccupations("welders", Language.EN, 10)).isEmpty();
    assertThat(tax.reader.childrenOf(occ("isco:72")))
        .extracting(OccupationView::code)
        .containsExactly(occ("isco:7213"));
  }

  @Test
  @DisplayName(
      "AC-BC02-03 AC-BC02-04 renaming and retiring a training program are published as RENAMED and RETIRED")
  void renameAndRetireTraining() {
    assertSuccess(tax.proposeTrainingProgram("TP-1", "دورة", "Course", null));
    assertSuccess(tax.proposeTrainingProgram("TP-2", "دورة ٢", "Course two", null));
    tax.givenPublished();
    tax.events.clear();

    assertSuccess(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.TRAINING_PROGRAM,
                "TP-1",
                "دورة متقدمة",
                "Advanced course",
                ADMIN)));
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.TRAINING_PROGRAM, "TP-2", "TP-1", ADMIN)));
    tax.givenPublished();

    assertThat(tax.reader.findTrainingProgram(tp("TP-1")).orElseThrow().labelEn())
        .isEqualTo("Advanced course");
    TrainingProgramView retired = tax.reader.findTrainingProgram(tp("TP-2")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(tp("TP-1"));
    assertThat(tax.reader.searchTrainingPrograms("course", Language.EN, 10))
        .extracting(TrainingProgramView::code)
        .containsExactly(tp("TP-1"));
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class).get(0).changes())
        .containsExactly(
            new TaxonomyChange(TaxonomyItemType.TRAINING_PROGRAM, "TP-1", ChangeType.RENAMED),
            new TaxonomyChange(TaxonomyItemType.TRAINING_PROGRAM, "TP-2", ChangeType.RETIRED));
  }

  @Test
  @DisplayName(
      "AC-BC02-04 INV-BC02-04 an occupation cannot be replaced by itself, an item of another type, an unknown code or a retired occupation")
  void occupationReplacementInvalid() {
    givenOccupationTreePublished();
    assertSuccess(tax.proposeTrainingProgram("TP-404", "دورة", "Course", null));
    assertSuccess(tax.proposeOccupation("isco:7214", "عمال", "Riveters", "isco:72"));
    tax.givenPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7214", null, ADMIN)));
    tax.givenPublished();

    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7212", "isco:7212", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7212", "TP-404", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7212", "isco:9999", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7212", "isco:7214", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.OCCUPATION, "isco:7212", "isco:72", ADMIN)));
  }

  @Test
  @DisplayName(
      "AC-BC02-10 ProposeAddOccupation and ProposeAddTrainingProgram by a JOB_SEEKER fail TAXONOMY_FORBIDDEN")
  void forbidden() {
    assertFailure(
        tax.bus.send(
            new ProposeAddOccupationCommand("isco:7", "الحرفيون", "Craft", null, null, JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
    assertFailure(
        tax.bus.send(
            new ProposeAddTrainingProgramCommand("TP-1", "دورة", "Course", null, JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
  }
}
