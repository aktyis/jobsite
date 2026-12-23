package org.jobsite.taxonomy.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.taxonomy.acceptance.support.ResultAssertions.assertSuccess;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.ADMIN;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.JOB_SEEKER;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.T0;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.en;
import static org.jobsite.taxonomy.acceptance.support.TaxonomyHarness.skill;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.taxonomy.acceptance.support.TaxonomyHarness;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.ProposeSynonymChangeCommand;
import org.jobsite.taxonomy.application.command.WithdrawProposalCommand;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.contracts.api.ProposedChangeView;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Slice S2 — change set, skill proposals, admin check (BC-02 §10 ProposeAddSkill,
 * ProposeSynonymChange, WithdrawProposal, GetCurrentChangeSet; INV-01, 02, 03, 10, 13, 14).
 */
@Tag("BC-02")
class ChangeSetProposalAcceptanceTest {

  private final TaxonomyHarness tax = new TaxonomyHarness();

  @Test
  @DisplayName(
      "T-BC02-A01 AC-BC02-01 AC-BC02-07 ProposeAddSkill opens a change set with an audited proposal that readers do not see")
  void proposeAddSkillOpensChangeSet() {
    tax.clock.advance(Duration.ofMinutes(5));

    ProposedChangeId id =
        assertSuccess(tax.proposeSkill("esco/S1.2.3", "لحام", "Welding", en("arc welding")));

    ChangeSetView changeSet = assertSuccess(tax.administration.currentChangeSet());
    assertThat(changeSet.changeSetId()).isNotNull();
    assertThat(changeSet.proposals())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.proposalId()).isEqualTo(id.value());
          assertThat(p.itemType()).isEqualTo(TaxonomyItemType.SKILL);
          assertThat(p.code()).isEqualTo("esco/S1.2.3");
          assertThat(p.changeType()).isEqualTo(ChangeType.ADDED);
          assertThat(p.proposedBy()).isEqualTo(ADMIN.userAccountId());
          assertThat(p.proposedAt()).isEqualTo(T0.plus(Duration.ofMinutes(5)));
        });
    assertThat(tax.reader.findSkill(skill("esco/S1.2.3"))).isEmpty();
    assertThat(tax.reader.searchSkills("weld", Language.EN, new SkillSearchOptions(10, true, null)))
        .isEmpty();
    assertThat(tax.events.events()).as("proposing publishes nothing").isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC02-07 AC-BC02-01 later proposals join the same OPEN change set, each with its own proposer and time")
  void proposalsJoinOpenChangeSet() {
    tax.givenProposedSkill("S1", "مهارة ١", "Skill one");
    tax.clock.advance(Duration.ofHours(1));
    Actor otherAdmin = TestActors.admin(TaxonomyHarness.OTHER_ADMIN_ACCOUNT, true);

    assertSuccess(
        tax.bus.send(
            new ProposeAddSkillCommand(
                "S2", "مهارة ٢", "Skill two", SkillType.SOFT, List.of(), null, otherAdmin)));

    ChangeSetView changeSet = assertSuccess(tax.administration.currentChangeSet());
    assertThat(changeSet.proposals())
        .extracting(ProposedChangeView::code, ProposedChangeView::proposedBy)
        .containsExactly(
            tuple("S1", ADMIN.userAccountId()), tuple("S2", TaxonomyHarness.OTHER_ADMIN_ACCOUNT));
    assertThat(changeSet.proposals().get(1).proposedAt()).isEqualTo(T0.plus(Duration.ofHours(1)));
  }

  @ParameterizedTest(name = "code \"{0}\"")
  @ValueSource(strings = {"bad code!", "-x", "", "  "})
  @DisplayName("AC-BC02-01 ProposeAddSkill with a code outside K-11 fails TAXONOMY_INVALID_CODE")
  void invalidCode(String code) {
    assertFailure(tax.proposeSkill(code, "لحام", "Welding"), "TAXONOMY_INVALID_CODE");
    assertThat(tax.changeSets.all()).isEmpty();
  }

  @Test
  @DisplayName("AC-BC02-01 a 65-character code fails TAXONOMY_INVALID_CODE, 64 characters are ok")
  void codeLength() {
    assertFailure(tax.proposeSkill("a".repeat(65), "لحام", "Welding"), "TAXONOMY_INVALID_CODE");
    assertSuccess(tax.proposeSkill("a".repeat(64), "لحام", "Welding"));
  }

  @ParameterizedTest(name = "code \"{0}\"")
  @ValueSource(strings = {"esco/S1.2.3", "isco:7212", "A-1_b"})
  @DisplayName("AC-BC02-01 K-11 codes with / : - _ . are accepted")
  void validCodes(String code) {
    assertSuccess(tax.proposeSkill(code, "لحام", "Welding"));
  }

  @Test
  @DisplayName("AC-BC02-01 a blank Arabic label fails TAXONOMY_LABEL_REQUIRED")
  void arabicLabelRequired() {
    assertFailure(tax.proposeSkill("S1", " ", "Welding"), "TAXONOMY_LABEL_REQUIRED");
    assertFailure(tax.proposeSkill("S1", null, "Welding"), "TAXONOMY_LABEL_REQUIRED");
  }

  @Test
  @DisplayName("AC-BC02-01 a blank English label fails TAXONOMY_LABEL_REQUIRED")
  void englishLabelRequired() {
    assertFailure(tax.proposeSkill("S1", "لحام", ""), "TAXONOMY_LABEL_REQUIRED");
    assertFailure(tax.proposeSkill("S1", "لحام", null), "TAXONOMY_LABEL_REQUIRED");
  }

  @Test
  @DisplayName(
      "AC-BC02-01 proposing a code that is already published fails TAXONOMY_CODE_ALREADY_EXISTS")
  void codeAlreadyPublished() {
    tax.givenReleaseWithSkill("S1");

    assertFailure(tax.proposeSkill("S1", "لحام", "Welding"), "TAXONOMY_CODE_ALREADY_EXISTS");
  }

  @Test
  @DisplayName(
      "AC-BC02-01 INV-BC02-10 a second proposal for the same (SKILL, code) in the draft fails TAXONOMY_CHANGE_CONFLICT")
  void oneProposalPerItem() {
    tax.givenProposedSkill("S1", "لحام", "Welding");

    assertFailure(
        tax.proposeSkill("S1", "لحام كهربائي", "Arc welding"), "TAXONOMY_CHANGE_CONFLICT");
    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals()).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC02-11 proposing a skill with a synonym of an ACTIVE skill (normalized) fails TAXONOMY_SYNONYM_CONFLICT")
  void synonymOfActiveSkill() {
    tax.givenProposedSkill("A", "إكسل", "Spreadsheets", en("excel"));
    tax.givenPublished();

    assertFailure(
        tax.proposeSkill("B", "جداول", "Tables", en("Excel ")), "TAXONOMY_SYNONYM_CONFLICT");
  }

  @Test
  @DisplayName(
      "AC-BC02-11 two proposals in the same draft cannot claim the same synonym (TAXONOMY_SYNONYM_CONFLICT)")
  void synonymClaimedInDraft() {
    tax.givenProposedSkill("A", "إكسل", "Spreadsheets", en("excel"));

    assertFailure(
        tax.proposeSkill("B", "جداول", "Tables", en("EXCEL")), "TAXONOMY_SYNONYM_CONFLICT");
  }

  @Test
  @DisplayName(
      "AC-BC02-11 ProposeSynonymChange adding another active skill's synonym fails TAXONOMY_SYNONYM_CONFLICT")
  void synonymChangeConflict() {
    tax.givenProposedSkill("A", "إكسل", "Spreadsheets", en("excel"));
    tax.givenProposedSkill("B", "جداول", "Tables");
    tax.givenPublished();

    assertFailure(
        tax.bus.send(new ProposeSynonymChangeCommand(skill("B"), List.of(en("excel")), ADMIN)),
        "TAXONOMY_SYNONYM_CONFLICT");
  }

  @Test
  @DisplayName("AC-BC02-03 ProposeSynonymChange for an unknown skill fails TAXONOMY_ITEM_NOT_FOUND")
  void synonymChangeUnknownSkill() {
    assertFailure(
        tax.bus.send(new ProposeSynonymChangeCommand(skill("nope"), List.of(en("x")), ADMIN)),
        "TAXONOMY_ITEM_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "AC-BC02-03 ProposeSynonymChange on a published skill is proposed as SYNONYM_CHANGED")
  void synonymChangeProposed() {
    tax.givenReleaseWithSkill("S1");

    ProposedChangeId id =
        assertSuccess(
            tax.bus.send(new ProposeSynonymChangeCommand(skill("S1"), List.of(en("weld")), ADMIN)));

    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.proposalId()).isEqualTo(id.value());
          assertThat(p.changeType()).isEqualTo(ChangeType.SYNONYM_CHANGED);
          assertThat(p.code()).isEqualTo("S1");
        });
  }

  @Test
  @DisplayName("AC-BC02-03 WithdrawProposal removes the proposal from the open change set")
  void withdrawProposal() {
    ProposedChangeId keep = tax.givenProposedSkill("S1", "لحام", "Welding");
    ProposedChangeId drop = tax.givenProposedSkill("S2", "نجارة", "Carpentry");

    Result<Void> result = tax.bus.send(new WithdrawProposalCommand(drop, ADMIN));

    assertSuccess(result);
    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals())
        .extracting(ProposedChangeView::proposalId)
        .containsExactly(keep.value());
    assertSuccess(tax.proposeSkill("S2", "نجارة", "Carpentry"));
  }

  @Test
  @DisplayName(
      "AC-BC02-03 WithdrawProposal of an unknown proposal fails TAXONOMY_PROPOSAL_NOT_FOUND")
  void withdrawUnknown() {
    tax.givenProposedSkill("S1", "لحام", "Welding");

    assertFailure(
        tax.bus.send(
            new WithdrawProposalCommand(
                new ProposedChangeId(UUID.fromString("00000000-0000-4000-8000-00000000ffff")),
                ADMIN)),
        "TAXONOMY_PROPOSAL_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC02-A09 AC-BC02-10 ProposeAddSkill by a JOB_SEEKER actor (in-process) fails TAXONOMY_FORBIDDEN and proposes nothing")
  void jobSeekerForbidden() {
    assertFailure(
        tax.bus.send(
            new ProposeAddSkillCommand(
                "S1", "لحام", "Welding", SkillType.HARD, List.of(), null, JOB_SEEKER)),
        "TAXONOMY_FORBIDDEN");
    assertThat(tax.changeSets.all()).isEmpty();
  }

  @Test
  @DisplayName("T-BC02-A09 AC-BC02-10 ProposeAddSkill by a guest fails TAXONOMY_FORBIDDEN")
  void guestForbidden() {
    assertFailure(
        tax.bus.send(
            new ProposeAddSkillCommand(
                "S1", "لحام", "Welding", SkillType.HARD, List.of(), null, Actor.guest())),
        "TAXONOMY_FORBIDDEN");
  }

  @Test
  @DisplayName(
      "T-BC02-A09 AC-BC02-10 WithdrawProposal by a non-admin fails TAXONOMY_FORBIDDEN and keeps the proposal")
  void withdrawForbidden() {
    ProposedChangeId id = tax.givenProposedSkill("S1", "لحام", "Welding");

    assertFailure(tax.bus.send(new WithdrawProposalCommand(id, JOB_SEEKER)), "TAXONOMY_FORBIDDEN");
    assertThat(assertSuccess(tax.administration.currentChangeSet()).proposals()).hasSize(1);
  }
}
