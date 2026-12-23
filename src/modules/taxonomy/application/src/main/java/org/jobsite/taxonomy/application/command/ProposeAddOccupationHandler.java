package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeAddOccupationCommand} (BC-02 §10). */
public final class ProposeAddOccupationHandler
    implements CommandHandler<ProposeAddOccupationCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeAddOccupationHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeAddOccupationCommand> commandType() {
    return ProposeAddOccupationCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeAddOccupationCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.addOccupation(
                c.code(), c.labelAr(), c.labelEn(), c.parentCode(), c.externalRef(), draft));
  }
}
