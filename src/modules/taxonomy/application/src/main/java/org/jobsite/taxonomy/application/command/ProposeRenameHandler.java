package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeRenameCommand} (BC-02 §10). */
public final class ProposeRenameHandler
    implements CommandHandler<ProposeRenameCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeRenameHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeRenameCommand> commandType() {
    return ProposeRenameCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeRenameCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.rename(
                ContractViews.toDomain(c.type()), c.code(), c.labelAr(), c.labelEn(), draft));
  }
}
