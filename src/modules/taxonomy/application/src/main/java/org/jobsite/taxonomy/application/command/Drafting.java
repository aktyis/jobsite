package org.jobsite.taxonomy.application.command;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposedChange;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.jobsite.taxonomy.domain.policy.CuratorPolicy;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;

/**
 * The propose flow shared by every "Propose…" handler: admin check (INV-BC02-14), validation of the
 * proposal against the current draft, then the proposal is recorded in the OPEN change set, which
 * the first proposal opens (BC-02 §5.7), with proposer and time (INV-BC02-13). Nothing is changed
 * or saved when validation fails.
 */
final class Drafting {

  private final TaxonomyChangeSetRepository changeSets;
  private final Clock clock;
  private final IdGenerator ids;
  private final CuratorPolicy curators = new CuratorPolicy();

  Drafting(TaxonomyChangeSetRepository changeSets, Clock clock, IdGenerator ids) {
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  Result<ProposedChangeId> propose(Actor actor, Function<List<Proposal>, Result<Proposal>> rule) {
    Result<Void> allowed = curators.authorize(actor);
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    var open = changeSets.findOpen();
    Result<Proposal> proposal =
        rule.apply(open.map(TaxonomyChangeSet::pendingProposals).orElse(List.of()));
    if (proposal.isFailure()) {
      return Result.failure(proposal.error());
    }
    TaxonomyChangeSet changeSet =
        open.orElseGet(() -> TaxonomyChangeSet.open(ChangeSetId.newId(ids), clock.instant()));
    Result<ProposedChange> recorded =
        changeSet.propose(
            ProposedChangeId.newId(ids), proposal.value(), actor.userAccountId(), clock.instant());
    if (recorded.isFailure()) {
      return Result.failure(recorded.error());
    }
    try {
      changeSets.save(changeSet);
    } catch (TaxonomyWriteConflictException e) {
      return Result.failure(TaxonomyErrors.concurrentChange());
    }
    return Result.success(recorded.value().id());
  }

  /** The admin check alone. */
  Result<Void> authorize(Actor actor) {
    return curators.authorize(actor);
  }
}
