package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ar;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.command.ProposeSynonymChangeCommand;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — skill read side, rename, retire (SearchSkills, findSkill(s), findSkillsByTerm,
 * ProposeRename, ProposeRetire; INV-04, INV-05; AC-02, 03, 04).
 */
@Tag("BC-02")
class SkillLifecycleAcceptanceTest {

  private static final SkillSearchOptions ACTIVE_ONLY = new SkillSearchOptions(20, false, null);
  private static final SkillSearchOptions WITH_RETIRED = new SkillSearchOptions(20, true, null);

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private void givenWeldingPublished() {
    tax.givenProposedSkill("S-WELD", "لحام", "Welding", en("arc welding"), ar("لحام كهربائي"));
    tax.givenProposedSkill("S-WELD-2", "لحام بالقوس", "Arc welding");
    tax.givenPublished();
  }

  @Test
  @DisplayName(
      "T-BC02-A04 AC-BC02-03 AC-BC02-04 after a retire is published, findSkill returns RETIRED + replacedBy, search excludes it unless includeRetired")
  void retireThenPublish() {
    givenWeldingPublished();
    tax.events.clear();

    assertSuccess(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", "S-WELD-2", ADMIN)));
    TaxonomyVersion version = assertSuccess(tax.publish());

    SkillView retired = tax.reader.findSkill(skill("S-WELD")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(skill("S-WELD-2"));
    assertThat(retired.labelAr()).isEqualTo("لحام");
    assertThat(retired.labelEn()).isEqualTo("Welding");
    assertThat(retired.lastChangedInVersion()).isEqualTo(version);
    assertThat(tax.reader.searchSkills("Welding", Language.EN, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("S-WELD-2"));
    assertThat(tax.reader.searchSkills("Welding", Language.EN, WITH_RETIRED))
        .extracting(SkillView::code)
        .containsExactlyInAnyOrder(skill("S-WELD"), skill("S-WELD-2"));
    assertThat(tax.reader.findSkills(List.of(skill("S-WELD"), skill("S-WELD-2"), skill("nope"))))
        .extracting(SkillView::code)
        .containsExactlyInAnyOrder(skill("S-WELD"), skill("S-WELD-2"));
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class))
        .singleElement()
        .satisfies(e ->
            assertThat(e.changes())
                .containsExactly(
                    new TaxonomyChange(TaxonomyItemType.SKILL, "S-WELD", ChangeType.RETIRED)));
  }

  @Test
  @DisplayName(
      "AC-BC02-04 a retired skill's synonyms no longer match findSkillsByTerm (ACTIVE only)")
  void retiredNotFoundByTerm() {
    givenWeldingPublished();
    assertThat(tax.reader.findSkillsByTerm("Arc Welding", Language.EN))
        .extracting(SkillView::code)
        .contains(skill("S-WELD"));

    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", null, ADMIN)));
    tax.givenPublished();

    assertThat(tax.reader.findSkillsByTerm("arc welding", Language.EN))
        .extracting(SkillView::code)
        .doesNotContain(skill("S-WELD"));
    assertThat(tax.reader.findSkill(skill("S-WELD")).orElseThrow().replacedBy()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC02-A05 AC-BC02-02 searchSkills(\"لحام\", AR) and (\"weld\", EN) both return Welding / لحام with both labels")
  void searchArabicAndEnglish() {
    givenWeldingPublished();

    List<SkillView> arabic = tax.reader.searchSkills("لحام", Language.AR, ACTIVE_ONLY);
    List<SkillView> english = tax.reader.searchSkills("weld", Language.EN, ACTIVE_ONLY);

    assertThat(arabic).extracting(SkillView::code).contains(skill("S-WELD"));
    assertThat(english).extracting(SkillView::code).contains(skill("S-WELD"));
    SkillView hit =
        english.stream().filter(s -> s.code().equals(skill("S-WELD"))).findFirst().orElseThrow();
    assertThat(hit.labelAr()).isEqualTo("لحام");
    assertThat(hit.labelEn()).isEqualTo("Welding");
    assertThat(hit.skillType()).isEqualTo(SkillType.HARD);
    assertThat(hit.synonyms()).containsExactlyInAnyOrder(en("arc welding"), ar("لحام كهربائي"));
  }

  @Test
  @DisplayName("T-BC02-A05 AC-BC02-02 a skill is found through a synonym that is not in its label")
  void searchBySynonym() {
    tax.givenProposedSkill("S-XL", "جداول البيانات", "Spreadsheets", en("excel"));
    tax.givenPublished();

    assertThat(tax.reader.searchSkills("exc", Language.EN, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("S-XL"));
  }

  @Test
  @DisplayName(
      "AC-BC02-02 Arabic spelling variants are normalized: \"اداره المشاريع\" finds \"إدارة  المشاريع\"")
  void arabicVariantsNormalized() {
    tax.givenProposedSkill("S-PM", "إدارة  المشاريع", "Project management");
    tax.givenPublished();

    assertThat(tax.reader.searchSkills("اداره المشاريع", Language.AR, ACTIVE_ONLY))
        .extracting(SkillView::code)
        .containsExactly(skill("S-PM"));
    assertThat(tax.reader.findSkillsByTerm("اداره المشاريع", Language.AR))
        .extracting(SkillView::code)
        .containsExactly(skill("S-PM"));
  }

  @Test
  @DisplayName("AC-BC02-02 searchSkills honours the skill type filter and the limit")
  void searchFilters() {
    tax.givenProposedSkill("S-1", "مهارة أ", "Skill alpha");
    tax.givenProposedSkill("S-2", "مهارة ب", "Skill beta");
    assertSuccess(
        tax.bus.send(
            new ProposeAddSkillCommand(
                "S-3", "مهارة ج", "Skill gamma", SkillType.SOFT, List.of(), null, ADMIN)));
    tax.givenPublished();

    assertThat(
            tax.reader.searchSkills(
                "skill", Language.EN, new SkillSearchOptions(20, false, SkillType.SOFT)))
        .extracting(SkillView::code)
        .containsExactly(skill("S-3"));
    assertThat(
            tax.reader.searchSkills("skill", Language.EN, new SkillSearchOptions(2, false, null)))
        .hasSize(2);
  }

  @Test
  @DisplayName(
      "AC-BC02-03 ProposeRename + publish changes both labels and reports RENAMED; the code stays")
  void renameSkill() {
    givenWeldingPublished();
    tax.events.clear();

    assertSuccess(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.SKILL, "S-WELD", "لحام المعادن", "Metal welding", ADMIN)));
    tax.givenPublished();

    SkillView view = tax.reader.findSkill(skill("S-WELD")).orElseThrow();
    assertThat(view.labelAr()).isEqualTo("لحام المعادن");
    assertThat(view.labelEn()).isEqualTo("Metal welding");
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class).get(0).changes())
        .containsExactly(new TaxonomyChange(TaxonomyItemType.SKILL, "S-WELD", ChangeType.RENAMED));
  }

  @Test
  @DisplayName(
      "AC-BC02-03 ProposeSynonymChange + publish replaces the synonyms and reports SYNONYM_CHANGED")
  void changeSynonyms() {
    givenWeldingPublished();
    tax.events.clear();

    assertSuccess(
        tax.bus.send(
            new ProposeSynonymChangeCommand(
                skill("S-WELD"), List.of(en("welder"), ar("لحيم")), ADMIN)));
    tax.givenPublished();

    assertThat(tax.reader.findSkill(skill("S-WELD")).orElseThrow().synonyms())
        .containsExactlyInAnyOrder(new TermView(Language.EN, "welder"), ar("لحيم"));
    assertThat(tax.reader.findSkillsByTerm("arc welding", Language.EN))
        .extracting(SkillView::code)
        .doesNotContain(skill("S-WELD"));
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class).get(0).changes())
        .containsExactly(
            new TaxonomyChange(TaxonomyItemType.SKILL, "S-WELD", ChangeType.SYNONYM_CHANGED));
  }

  @Test
  @DisplayName("AC-BC02-03 ProposeRename of an unknown skill fails TAXONOMY_ITEM_NOT_FOUND")
  void renameUnknown() {
    assertFailure(
        tax.bus.send(new ProposeRenameCommand(TaxonomyItemType.SKILL, "nope", "س", "x", ADMIN)),
        "TAXONOMY_ITEM_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC02-03 ProposeRename with a blank label fails TAXONOMY_LABEL_REQUIRED")
  void renameBlankLabel() {
    givenWeldingPublished();

    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(TaxonomyItemType.SKILL, "S-WELD", "لحام", " ", ADMIN)),
        "TAXONOMY_LABEL_REQUIRED");
  }

  @Test
  @DisplayName(
      "AC-BC02-03 INV-BC02-10 renaming and retiring the same skill in one draft fails TAXONOMY_CHANGE_CONFLICT")
  void renameAndRetireConflict() {
    givenWeldingPublished();
    assertSuccess(
        tax.bus.send(
            new ProposeRenameCommand(TaxonomyItemType.SKILL, "S-WELD", "لحام", "Weld", ADMIN)));

    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", null, ADMIN)),
        "TAXONOMY_CHANGE_CONFLICT");
  }

  @Test
  @DisplayName("AC-BC02-03 ProposeRetire of an unknown skill fails TAXONOMY_ITEM_NOT_FOUND")
  void retireUnknown() {
    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "nope", null, ADMIN)),
        "TAXONOMY_ITEM_NOT_FOUND");
  }

  @Test
  @DisplayName("AC-BC02-03 ProposeRetire of a RETIRED skill fails TAXONOMY_ITEM_ALREADY_RETIRED")
  void retireTwice() {
    givenWeldingPublished();
    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", null, ADMIN)));
    tax.givenPublished();

    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", null, ADMIN)),
        "TAXONOMY_ITEM_ALREADY_RETIRED");
  }

  @Test
  @DisplayName(
      "AC-BC02-03 INV-BC02-04 ProposeRetire with replacedBy = itself fails TAXONOMY_REPLACEMENT_INVALID")
  void replacementSelf() {
    givenWeldingPublished();

    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", "S-WELD", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC02-03 INV-BC02-04 ProposeRetire with a RETIRED or unknown replacement fails TAXONOMY_REPLACEMENT_INVALID")
  void replacementNotActive() {
    givenWeldingPublished();
    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD-2", null, ADMIN)));
    tax.givenPublished();

    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", "S-WELD-2", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", "unknown-code", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC02-11 a retired skill's synonym may be reused by a new skill (only ACTIVE skills own synonyms)")
  void retiredSynonymReusable() {
    givenWeldingPublished();
    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-WELD", null, ADMIN)));
    tax.givenPublished();

    assertSuccess(tax.proposeSkill("S-NEW", "لحام حديث", "Modern welding", en("arc welding")));
  }

  @Test
  @DisplayName("AC-BC02-10 ProposeRename and ProposeRetire by a JOB_SEEKER fail TAXONOMY_FORBIDDEN")
  void renameRetireForbidden() {
    givenWeldingPublished();

    assertFailure(
        tax.bus.send(
            new ProposeRenameCommand(
                TaxonomyItemType.SKILL, "S-WELD", "لحام", "Weld", TaxonomyHarness.JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
    assertFailure(
        tax.bus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.SKILL, "S-WELD", null, TaxonomyHarness.JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
  }
}
