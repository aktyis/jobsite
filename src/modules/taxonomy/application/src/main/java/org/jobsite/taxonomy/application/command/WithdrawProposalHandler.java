package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;

/** {@link WithdrawProposalCommand} (BC-02 §10). */
public final class WithdrawProposalHandler
    implements CommandHandler<WithdrawProposalCommand, Void> {

  private final Drafting drafting;
  private final TaxonomyChangeSetRepository changeSets;

  WithdrawProposalHandler(Drafting drafting, TaxonomyChangeSetRepository changeSets) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
  }

  @Override
  public Class<WithdrawProposalCommand> commandType() {
    return WithdrawProposalCommand.class;
  }

  @Override
  public Result<Void> handle(WithdrawProposalCommand c) {
    Result<Void> allowed = drafting.authorize(c.actor());
    if (allowed.isFailure()) {
      return allowed;
    }
    var open = changeSets.findOpen();
    if (open.isEmpty() || c.id() == null) {
      return Result.failure(TaxonomyErrors.proposalNotFound());
    }
    TaxonomyChangeSet changeSet = open.get();
    Result<Void> withdrawn = changeSet.withdraw(c.id());
    if (withdrawn.isFailure()) {
      return withdrawn;
    }
    try {
      changeSets.save(changeSet);
    } catch (TaxonomyWriteConflictException e) {
      return Result.failure(TaxonomyErrors.concurrentChange());
    }
    return withdrawn;
  }
}
