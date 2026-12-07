package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeAddTrainingProgramCommand} (BC-02 §10). */
public final class ProposeAddTrainingProgramHandler
    implements CommandHandler<ProposeAddTrainingProgramCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeAddTrainingProgramHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeAddTrainingProgramCommand> commandType() {
    return ProposeAddTrainingProgramCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeAddTrainingProgramCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.addTrainingProgram(c.code(), c.labelAr(), c.labelEn(), c.provider(), draft));
  }
}
