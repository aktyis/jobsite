package org.jobsite.taxonomy.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** A proposal recorded in a change set (BC-02 §5.6) with its audit fields (INV-BC02-13). */
public final class ProposedChange extends Entity<ProposedChangeId> {

  private final Proposal proposal;
  private final UserAccountId proposedBy;
  private final Instant proposedAt;

  private ProposedChange(
      ProposedChangeId id, Proposal proposal, UserAccountId proposedBy, Instant proposedAt) {
    super(id);
    this.proposal = Objects.requireNonNull(proposal, "proposal");
    this.proposedBy = Objects.requireNonNull(proposedBy, "proposedBy");
    this.proposedAt = Objects.requireNonNull(proposedAt, "proposedAt");
  }

  /** Rehydration from persistence (and creation by the change set). */
  public static ProposedChange rehydrate(
      ProposedChangeId id, Proposal proposal, UserAccountId proposedBy, Instant proposedAt) {
    return new ProposedChange(id, proposal, proposedBy, proposedAt);
  }

  public Proposal proposal() {
    return proposal;
  }

  public TaxonomyItemType itemType() {
    return proposal.itemType();
  }

  public String code() {
    return proposal.code();
  }

  public ChangeType changeType() {
    return proposal.changeType();
  }

  public ProposalData data() {
    return proposal.data();
  }

  public UserAccountId proposedBy() {
    return proposedBy;
  }

  public Instant proposedAt() {
    return proposedAt;
  }
}
