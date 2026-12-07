package org.jobsite.taxonomy.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;

/** Withdraw a proposal from the open change set (BC-02 §10 WithdrawProposal). */
public record WithdrawProposalCommand(ProposedChangeId id, Actor actor) implements Command<Void> {}
