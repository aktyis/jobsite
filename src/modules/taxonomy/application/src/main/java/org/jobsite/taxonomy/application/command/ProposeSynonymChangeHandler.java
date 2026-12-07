package org.jobsite.taxonomy.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.service.ChangeProposer;

/** {@link ProposeSynonymChangeCommand} (BC-02 §10). */
public final class ProposeSynonymChangeHandler
    implements CommandHandler<ProposeSynonymChangeCommand, ProposedChangeId> {

  private final Drafting drafting;
  private final ChangeProposer proposer;

  ProposeSynonymChangeHandler(Drafting drafting, ChangeProposer proposer) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.proposer = Objects.requireNonNull(proposer, "proposer");
  }

  @Override
  public Class<ProposeSynonymChangeCommand> commandType() {
    return ProposeSynonymChangeCommand.class;
  }

  @Override
  public Result<ProposedChangeId> handle(ProposeSynonymChangeCommand c) {
    if (drafting.authorize(c.actor()).isFailure()) {
      return Result.failure(drafting.authorize(c.actor()).error());
    }
    var terms = Terms.of(c.synonyms());
    if (terms.isFailure()) {
      return Result.failure(terms.error());
    }
    return drafting.propose(
        c.actor(), draft -> proposer.changeSynonyms(c.code(), terms.value(), draft));
  }
}
