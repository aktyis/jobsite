package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeAddReferenceItemCommand} (BC-02 §10). */
public final class ProposeAddReferenceItemHandler
    implements CommandHandler<ProposeAddReferenceItemCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeAddReferenceItemHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeAddReferenceItemCommand> commandType() {
    return ProposeAddReferenceItemCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeAddReferenceItemCommand c) {
    return drafting.propose(
        c.actor(),
        draft ->
            proposer.addReferenceItem(
                ContractViews.toDomain(c.key()),
                c.code(),
                c.labelAr(),
                c.labelEn(),
                c.order(),
                c.attributes(),
                draft));
  }
}
