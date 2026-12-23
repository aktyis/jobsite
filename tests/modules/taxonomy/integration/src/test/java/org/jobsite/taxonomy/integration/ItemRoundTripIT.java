package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.application.command.ProposeAddOccupationCommand;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeAddTrainingProgramCommand;
import org.jobsite.taxonomy.application.command.ProposeReferenceItemChangeCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slices S6, S7 — repository round-trip of Occupation, TrainingProgram and ReferenceList through
 * propose → publish → TaxonomyReader on PostgreSQL (Foundations §10.5; AC-02, 04, 12, 13, 16, 17).
 */
class ItemRoundTripIT extends TaxonomyIntegrationTest {

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private void ok(Result<ProposedChangeId> r) {
    assertThat(r.isSuccess()).as(describe(r)).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC02-02 AC-BC02-12 occupations round-trip with their parent; search AR/EN and childrenOf read PostgreSQL")
  void occupations() {
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:7", "الحرفيون", "Craft workers", null, null, ADMIN)));
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:72", "عمال المعادن", "Metal workers", "isco:7", null, ADMIN)));
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:7212",
                "عمال اللحام",
                "Welders",
                "isco:72",
                java.net.URI.create("http://data.europa.eu/esco/isco/C7212"),
                ADMIN)));
    givenPublished();

    OccupationView welders = reader.findOccupation(new OccupationCode("isco:7212")).orElseThrow();
    assertThat(welders.labelAr()).isEqualTo("عمال اللحام");
    assertThat(welders.parent()).isEqualTo(new OccupationCode("isco:72"));
    assertThat(welders.status()).isEqualTo(TaxonomyItemStatus.ACTIVE);
    assertThat(reader.childrenOf(null))
        .extracting(OccupationView::code)
        .containsExactly(new OccupationCode("isco:7"));
    assertThat(reader.childrenOf(new OccupationCode("isco:72")))
        .extracting(OccupationView::code)
        .containsExactly(new OccupationCode("isco:7212"));
    assertThat(reader.searchOccupations("لحام", Language.AR, 10))
        .extracting(OccupationView::code)
        .containsExactly(new OccupationCode("isco:7212"));
    assertThat(reader.searchOccupations("metal", Language.EN, 10))
        .extracting(OccupationView::code)
        .containsExactly(new OccupationCode("isco:72"));
  }

  @Test
  @DisplayName(
      "AC-BC02-04 a retired occupation leaves search and childrenOf but lookup returns RETIRED + replacedBy")
  void retiredOccupation() {
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:7", "الحرفيون", "Craft workers", null, null, ADMIN)));
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:7212", "عمال اللحام", "Welders", "isco:7", null, ADMIN)));
    ok(
        commandBus.send(
            new ProposeAddOccupationCommand(
                "isco:7213", "عمال الصفائح", "Sheet-metal workers", "isco:7", null, ADMIN)));
    givenPublished();
    ok(
        commandBus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.OCCUPATION, "isco:7212", "isco:7213", ADMIN)));
    givenPublished();

    OccupationView retired = reader.findOccupation(new OccupationCode("isco:7212")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(new OccupationCode("isco:7213"));
    assertThat(reader.searchOccupations("welders", Language.EN, 10)).isEmpty();
    assertThat(reader.childrenOf(new OccupationCode("isco:7")))
        .extracting(OccupationView::code)
        .containsExactly(new OccupationCode("isco:7213"));
  }

  @Test
  @DisplayName("AC-BC02-02 training programs round-trip with provider and are searchable AR/EN")
  void trainingPrograms() {
    ok(
        commandBus.send(
            new ProposeAddTrainingProgramCommand(
                "TP-1", "دورة إدارة المشاريع", "Project management course", "PEF", ADMIN)));
    givenPublished();

    TrainingProgramView tp =
        reader.findTrainingProgram(new TrainingProgramCode("TP-1")).orElseThrow();
    assertThat(tp.provider()).isEqualTo("PEF");
    assertThat(tp.labelAr()).isEqualTo("دورة إدارة المشاريع");
    assertThat(reader.searchTrainingPrograms("اداره", Language.AR, 10))
        .extracting(TrainingProgramView::code)
        .containsExactly(new TrainingProgramCode("TP-1"));
    assertThat(reader.searchTrainingPrograms("course", Language.EN, 10))
        .extracting(TrainingProgramView::code)
        .containsExactly(new TrainingProgramCode("TP-1"));
  }

  @Test
  @DisplayName(
      "AC-BC02-13 AC-BC02-16 reference items round-trip with order and attributes; a reference item change updates the order (RENAMED)")
  void referenceItems() {
    ok(
        commandBus.send(
            new ProposeAddReferenceItemCommand(
                ReferenceListKey.EDUCATION_LEVEL,
                "BACHELOR",
                "بكالوريوس",
                "Bachelor",
                1,
                Map.of(),
                ADMIN)));
    ok(
        commandBus.send(
            new ProposeAddReferenceItemCommand(
                ReferenceListKey.EDUCATION_LEVEL,
                "MASTER",
                "ماجستير",
                "Master",
                2,
                Map.of(),
                ADMIN)));
    givenPublished();
    ok(
        commandBus.send(
            new ProposeReferenceItemChangeCommand(
                ReferenceListKey.GOVERNORATE, "PS-GZA", 20, null, ADMIN)));
    givenPublished();

    assertThat(reader.referenceList(ReferenceListKey.EDUCATION_LEVEL, false).orElseThrow().items())
        .extracting(ReferenceItemView::code, ReferenceItemView::order)
        .containsExactlyInAnyOrder(tuple("BACHELOR", 1), tuple("MASTER", 2));
    ReferenceItemView gaza =
        reader.referenceList(ReferenceListKey.GOVERNORATE, false).orElseThrow().items().stream()
            .filter(i -> i.code().equals("PS-GZA"))
            .findFirst()
            .orElseThrow();
    assertThat(gaza.order()).isEqualTo(20);
    assertThat(gaza.attributes()).containsEntry("region", "GAZA");
  }

  /**
   * Undo the order change on the baseline item (resetToBaseline keeps baseline rows as they are).
   */
  @AfterEach
  void restoreGaza() {
    jdbc.sql(
            "UPDATE taxonomy.reference_list_item SET sort_order = 13"
                + " WHERE list_key = 'GOVERNORATE' AND code = 'PS-GZA'")
        .update();
  }
}
