package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeRetireCommand} (BC-02 §10). */
public final class ProposeRetireHandler
    implements CommandHandler<ProposeRetireCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeRetireHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeRetireCommand> commandType() {
    return ProposeRetireCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeRetireCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.retire(ContractViews.toDomain(c.type()), c.code(), c.replacedBy(), draft));
  }
}
