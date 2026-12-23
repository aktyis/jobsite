package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeReferenceItemChangeCommand} (BC-02 §10). */
public final class ProposeReferenceItemChangeHandler
    implements CommandHandler<ProposeReferenceItemChangeCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeReferenceItemChangeHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeReferenceItemChangeCommand> commandType() {
    return ProposeReferenceItemChangeCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeReferenceItemChangeCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.changeReferenceItem(
                ContractViews.toDomain(c.key()), c.code(), c.order(), c.attributes(), draft));
  }
}
