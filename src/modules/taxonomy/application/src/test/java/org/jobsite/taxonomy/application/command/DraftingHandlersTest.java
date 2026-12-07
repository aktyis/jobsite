package org.jobsite.taxonomy.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Propose (via {@link Drafting}) and withdraw: authorize first, lost races (code review S2, S7).
 */
@Tag("BC-02")
class DraftingHandlersTest extends HandlerTestSupport {

  private ProposeAddSkillCommand addSkill(String code) {
    return new ProposeAddSkillCommand(
        code, "م", "S " + code, SkillType.HARD, List.of(), null, admin());
  }

  @Test
  void firstProposalOpensTheDraft() {
    var id = addSkillHandler().handle(addSkill("S1"));

    assertThat(id.isSuccess()).isTrue();
    assertThat(changeSets.stored.isOpen()).isTrue();
    assertThat(changeSets.stored.openedAt()).isEqualTo(NOW);
    assertThat(changeSets.stored.proposals())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.id()).isEqualTo(id.value());
          assertThat(p.proposedBy()).isEqualTo(ADMIN_ID);
          assertThat(p.proposedAt()).isEqualTo(NOW);
        });
  }

  @Test
  void nonAdminProposalIsForbiddenAndOpensNothing() {
    var result =
        addSkillHandler()
            .handle(
                new ProposeAddSkillCommand(
                    "S1", "م", "S", SkillType.HARD, List.of(), null, jobSeeker()));

    assertFailure(result, TaxonomyErrors.FORBIDDEN);
    assertThat(changeSets.stored).isNull();
  }

  @Test
  void invalidProposalSavesNothing() {
    assertFailure(addSkillHandler().handle(addSkill("bad code!")), TaxonomyErrors.INVALID_CODE);
    assertThat(changeSets.saves).isZero();
  }

  @Test
  void concurrentFirstProposalIsChangeConflict() {
    changeSets.onSave = new TaxonomyWriteConflictException("ux_change_set_open", null);

    assertFailure(addSkillHandler().handle(addSkill("S1")), TaxonomyErrors.CHANGE_CONFLICT);
  }

  @Test
  void withdrawRemovesTheProposal() {
    TaxonomyChangeSet cs = draftWithSkills("S1", "S2");
    ProposedChangeId first = cs.proposals().get(0).id();

    var result = withdrawHandler().handle(new WithdrawProposalCommand(first, admin()));

    assertThat(result.isSuccess()).isTrue();
    assertThat(changeSets.saves).isEqualTo(1);
    assertThat(changeSets.stored.pendingProposals()).hasSize(1);
  }

  @Test
  void withdrawUnknownProposalSavesNothing() {
    draftWithSkills("S1");

    var result =
        withdrawHandler().handle(new WithdrawProposalCommand(ProposedChangeId.newId(ids), admin()));

    assertFailure(result, TaxonomyErrors.PROPOSAL_NOT_FOUND);
    assertThat(changeSets.saves).isZero();
  }

  @Test
  void withdrawWithoutDraftOrIdIsNotFound() {
    assertFailure(
        withdrawHandler().handle(new WithdrawProposalCommand(ProposedChangeId.newId(ids), admin())),
        TaxonomyErrors.PROPOSAL_NOT_FOUND);
    draftWithSkills("S1");
    assertFailure(
        withdrawHandler().handle(new WithdrawProposalCommand(null, admin())),
        TaxonomyErrors.PROPOSAL_NOT_FOUND);
  }

  @Test
  void withdrawByNonAdminIsForbidden() {
    TaxonomyChangeSet cs = draftWithSkills("S1");

    assertFailure(
        withdrawHandler()
            .handle(new WithdrawProposalCommand(cs.proposals().get(0).id(), jobSeeker())),
        TaxonomyErrors.FORBIDDEN);
    assertThat(changeSets.saves).isZero();
  }

  @Test
  void withdrawLostRaceIsChangeConflict() {
    TaxonomyChangeSet cs = draftWithSkills("S1");
    changeSets.onSave = new TaxonomyWriteConflictException("stale", null);

    assertFailure(
        withdrawHandler().handle(new WithdrawProposalCommand(cs.proposals().get(0).id(), admin())),
        TaxonomyErrors.CHANGE_CONFLICT);
  }
}
