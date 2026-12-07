package org.jobsite.taxonomy.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * The administrators' draft (BC-02 §5.6, BC02-Q01): OPEN → PUBLISHED. Holds at most one proposal
 * per (item type, code) (INV-BC02-10); proposals stay invisible to readers until published.
 */
public final class TaxonomyChangeSet extends AggregateRoot<ChangeSetId> {

  private ChangeSetStatus status;
  private final List<ProposedChange> proposals;
  private final Instant openedAt;
  private Instant publishedAt;
  private TaxonomyVersion publishedVersion;

  private TaxonomyChangeSet(
      ChangeSetId id,
      long version,
      ChangeSetStatus status,
      List<ProposedChange> proposals,
      Instant openedAt,
      Instant publishedAt,
      TaxonomyVersion publishedVersion) {
    super(id, version);
    this.status = Objects.requireNonNull(status, "status");
    this.proposals = new ArrayList<>(proposals);
    this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
    this.publishedAt = publishedAt;
    this.publishedVersion = publishedVersion;
  }

  /** A new OPEN change set (opened by the first proposal). */
  public static TaxonomyChangeSet open(ChangeSetId id, Instant now) {
    return new TaxonomyChangeSet(id, 0, ChangeSetStatus.OPEN, List.of(), now, null, null);
  }

  /** Rehydration from persistence; {@code proposals} in proposal order. */
  public static TaxonomyChangeSet rehydrate(
      ChangeSetId id,
      ChangeSetStatus status,
      List<ProposedChange> proposals,
      Instant openedAt,
      Instant publishedAt,
      TaxonomyVersion publishedVersion,
      long version) {
    return new TaxonomyChangeSet(
        id, version, status, proposals, openedAt, publishedAt, publishedVersion);
  }

  /** Records a validated proposal; {@code TAXONOMY_CHANGE_CONFLICT} if the item has one. */
  public Result<ProposedChange> propose(
      ProposedChangeId id, Proposal proposal, UserAccountId proposedBy, Instant now) {
    requireOpen();
    if (hasProposalFor(proposal.itemType(), proposal.code())) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    ProposedChange change = ProposedChange.rehydrate(id, proposal, proposedBy, now);
    proposals.add(change);
    return Result.success(change);
  }

  /** Removes a proposal; {@code TAXONOMY_PROPOSAL_NOT_FOUND} if it is not in this draft. */
  public Result<Void> withdraw(ProposedChangeId id) {
    requireOpen();
    boolean removed = proposals.removeIf(p -> p.id().equals(id));
    return removed ? Result.success() : Result.failure(TaxonomyErrors.proposalNotFound());
  }

  /** OPEN → PUBLISHED as release {@code version}; an empty change set cannot be published. */
  public Result<Void> markPublished(TaxonomyVersion version, Instant now) {
    if (status != ChangeSetStatus.OPEN) {
      return Result.failure(TaxonomyErrors.concurrentPublish());
    }
    if (proposals.isEmpty()) {
      return Result.failure(TaxonomyErrors.changeSetEmpty());
    }
    this.status = ChangeSetStatus.PUBLISHED;
    this.publishedVersion = Objects.requireNonNull(version, "version");
    this.publishedAt = Objects.requireNonNull(now, "now");
    return Result.success();
  }

  public boolean hasProposalFor(TaxonomyItemType type, String code) {
    return proposals.stream().anyMatch(p -> p.proposal().concerns(type, code));
  }

  /** The proposals' content in proposal order (the draft seen by the validation rules). */
  public List<Proposal> pendingProposals() {
    return proposals.stream().map(ProposedChange::proposal).toList();
  }

  public List<ProposedChange> proposals() {
    return List.copyOf(proposals);
  }

  public boolean isOpen() {
    return status == ChangeSetStatus.OPEN;
  }

  public boolean isEmpty() {
    return proposals.isEmpty();
  }

  public ChangeSetStatus status() {
    return status;
  }

  public Instant openedAt() {
    return openedAt;
  }

  /** When it was published, or {@code null}. */
  public Instant publishedAt() {
    return publishedAt;
  }

  /** The release it became, or {@code null}. */
  public TaxonomyVersion publishedVersion() {
    return publishedVersion;
  }

  private void requireOpen() {
    if (status != ChangeSetStatus.OPEN) {
      throw new IllegalStateException("change set " + id() + " is " + status);
    }
  }
}
