package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.command.WithdrawProposalCommand;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T1 and T6 (build/reviews/BC-02.mutation.md): the publish-time re-check of
 * INV-03, INV-04 and INV-06 on the post-release state (§14.1 step 3, AC-11, AC-12; error codes per
 * P3-BC02-MUT-D1), and INV-04 against the draft at propose time.
 */
@Tag("BC-02")
class PublishRecheckMutationTest {

  private final TaxonomyHarness tax = new TaxonomyHarness();

  private ProposedChangeId retire(TaxonomyItemType type, String code, String replacedBy) {
    return assertSuccess(tax.bus.send(new ProposeRetireCommand(type, code, replacedBy, ADMIN)));
  }

  /** A failed publish leaves no release, no #36 and the draft OPEN with its proposals. */
  private void assertNothingPublished(TaxonomyVersion before, String... pendingCodes) {
    assertThat(tax.reader.currentVersion()).isEqualTo(before);
    assertThat(tax.releases.all()).hasSize((int) before.value());
    assertThat(tax.events.eventsOfType(TaxonomyUpdated.class)).isEmpty();
    assertThat(tax.changeSets.findOpen())
        .get()
        .extracting(TaxonomyChangeSet::status)
        .isEqualTo(ChangeSetStatus.OPEN);
    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals())
        .extracting(ProposedChangeView::code)
        .containsExactly(pendingCodes);
  }

  @Test
  @DisplayName(
      "T1a INV-BC02-03 AC-BC02-11 a synonym freed by a retire that is then withdrawn is rejected at publish (TAXONOMY_SYNONYM_CONFLICT)")
  void synonymConflictAfterWithdrawnRetire() {
    tax.givenProposedSkill("S-ONE", "مهارة واحد", "Skill one", en("foo"));
    TaxonomyVersion before = tax.givenPublished();
    ProposedChangeId retireOne = retire(TaxonomyItemType.SKILL, "S-ONE", null);
    tax.givenProposedSkill("S-TWO", "مهارة اثنان", "Skill two", en("foo"));
    assertSuccess(tax.bus.send(new WithdrawProposalCommand(retireOne, ADMIN)));
    tax.events.clear();

    assertFailure(tax.publish(), "TAXONOMY_SYNONYM_CONFLICT");

    assertNothingPublished(before, "S-TWO");
    assertThat(tax.reader.findSkill(skill("S-TWO"))).isEmpty();
    assertThat(tax.reader.findSkill(skill("S-ONE")).orElseThrow().status())
        .isEqualTo(TaxonomyItemStatus.ACTIVE);
  }

  @Test
  @DisplayName(
      "T1b INV-BC02-06 AC-BC02-12 an occupation whose draft parent was withdrawn is rejected at publish (TAXONOMY_PARENT_NOT_FOUND)")
  void orphanOccupationAfterWithdrawnParent() {
    TaxonomyVersion before = tax.givenReleaseWithSkill("S-SEED");
    ProposedChangeId parent =
        assertSuccess(tax.proposeOccupation("isco:7", "الحرفيون", "Craft workers", null));
    assertSuccess(tax.proposeOccupation("isco:72", "عمال المعادن", "Metal workers", "isco:7"));
    assertSuccess(tax.bus.send(new WithdrawProposalCommand(parent, ADMIN)));
    tax.events.clear();

    assertFailure(tax.publish(), "TAXONOMY_PARENT_NOT_FOUND");

    assertNothingPublished(before, "isco:72");
    assertThat(tax.reader.findOccupation(new OccupationCode("isco:72"))).isEmpty();
  }

  @Test
  @DisplayName(
      "T1c INV-BC02-04 a replacement that the same draft retires is rejected at publish (TAXONOMY_REPLACEMENT_INVALID)")
  void replacementRetiredInSameDraft() {
    tax.givenProposedSkill("S-A", "مهارة أ", "Skill A");
    tax.givenProposedSkill("S-B", "مهارة ب", "Skill B");
    TaxonomyVersion before = tax.givenPublished();
    retire(TaxonomyItemType.SKILL, "S-A", "S-B");
    retire(TaxonomyItemType.SKILL, "S-B", null);
    tax.events.clear();

    assertFailure(tax.publish(), "TAXONOMY_REPLACEMENT_INVALID");

    assertNothingPublished(before, "S-A", "S-B");
    assertThat(tax.reader.findSkill(skill("S-A")).orElseThrow().status())
        .isEqualTo(TaxonomyItemStatus.ACTIVE);
    assertThat(tax.reader.findSkill(skill("S-B")).orElseThrow().status())
        .isEqualTo(TaxonomyItemStatus.ACTIVE);
  }

  @Test
  @DisplayName(
      "T6 INV-BC02-04 retiring with a replacement that the draft already retires fails TAXONOMY_REPLACEMENT_INVALID at propose time")
  void replacementRetiredByDraftAtPropose() {
    tax.givenProposedSkill("S-X", "مهارة س", "Skill X");
    tax.givenProposedSkill("S-Y", "مهارة ص", "Skill Y");
    tax.givenPublished();
    retire(TaxonomyItemType.SKILL, "S-Y", null);

    assertFailure(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-X", "S-Y", ADMIN)),
        "TAXONOMY_REPLACEMENT_INVALID");
    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals())
        .extracting(ProposedChangeView::code)
        .containsExactly("S-Y");
  }

  @Test
  @DisplayName(
      "T6 INV-BC02-04 a replacement added in the same draft is accepted, and after publish the item is RETIRED with that replacedBy")
  void replacementAddedByDraftAtPropose() {
    tax.givenProposedSkill("S-X", "مهارة س", "Skill X");
    tax.givenPublished();
    tax.givenProposedSkill("S-Z", "مهارة ز", "Skill Z");

    assertSuccess(
        tax.bus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "S-X", "S-Z", ADMIN)));
    tax.givenPublished();

    SkillView retired = tax.reader.findSkill(skill("S-X")).orElseThrow();
    assertThat(retired.status()).isEqualTo(TaxonomyItemStatus.RETIRED);
    assertThat(retired.replacedBy()).isEqualTo(skill("S-Z"));
    assertThat(tax.reader.findSkill(skill("S-Z")).orElseThrow().status())
        .isEqualTo(TaxonomyItemStatus.ACTIVE);
  }
}
