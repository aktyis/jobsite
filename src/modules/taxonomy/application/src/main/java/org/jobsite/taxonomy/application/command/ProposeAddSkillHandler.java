package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeAddSkillCommand} (BC-02 §10). */
public final class ProposeAddSkillHandler
    implements CommandHandler<ProposeAddSkillCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeAddSkillHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeAddSkillCommand> commandType() {
    return ProposeAddSkillCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeAddSkillCommand c) {
    if (drafting.authorize(c.actor()).isFailure()) {
      return Result.failure(drafting.authorize(c.actor()).error());
    }
    var terms = Terms.of(c.synonyms());
    if (terms.isFailure()) {
      return Result.failure(terms.error());
    }
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.addSkill(
                c.code(),
                c.labelAr(),
                c.labelEn(),
                ContractViews.toDomain(c.type()),
                terms.value(),
                c.externalRef(),
                draft));
  }
}
