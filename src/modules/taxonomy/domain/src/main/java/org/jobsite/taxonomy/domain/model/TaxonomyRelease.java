package org.jobsite.taxonomy.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Entity;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * An immutable, published set of changes with its version (BC-02 §5.5; INV-BC02-08, 09, 13). An
 * {@code Entity}, not an {@code AggregateRoot}: it has no optimistic-lock version (never updated)
 * and its {@code version()} is the release version (test seam TS-9). Created by {@code
 * TaxonomyReleaseFactory} (non-empty) or rehydrated (incl. baseline release 1).
 */
public final class TaxonomyRelease extends Entity<TaxonomyReleaseId> {

  private final List<ReleaseChange> changes;
  private final UserAccountId publishedBy;
  private final Instant publishedAt;
  private final ChangeSetId changeSetId;

  private TaxonomyRelease(
      TaxonomyVersion version,
      List<ReleaseChange> changes,
      UserAccountId publishedBy,
      Instant publishedAt,
      ChangeSetId changeSetId) {
    super(new TaxonomyReleaseId(version));
    this.changes = List.copyOf(changes);
    this.publishedBy = Objects.requireNonNull(publishedBy, "publishedBy");
    this.publishedAt = Objects.requireNonNull(publishedAt, "publishedAt");
    this.changeSetId = changeSetId;
  }

  /** A release with at least one change (used by the factory). */
  public static TaxonomyRelease create(
      TaxonomyVersion version,
      List<ReleaseChange> changes,
      UserAccountId publishedBy,
      Instant publishedAt,
      ChangeSetId changeSetId) {
    if (changes.isEmpty()) {
      throw new IllegalArgumentException("a release needs at least one change");
    }
    // Only the baseline release (rehydrate) has no change set (code review N8).
    Objects.requireNonNull(changeSetId, "changeSetId");
    return new TaxonomyRelease(version, changes, publishedBy, publishedAt, changeSetId);
  }

  /** Rehydration from persistence ({@code changeSetId} is null for the baseline release). */
  public static TaxonomyRelease rehydrate(
      TaxonomyVersion version,
      List<ReleaseChange> changes,
      UserAccountId publishedBy,
      Instant publishedAt,
      ChangeSetId changeSetId) {
    return new TaxonomyRelease(version, changes, publishedBy, publishedAt, changeSetId);
  }

  public TaxonomyVersion version() {
    return id().version();
  }

  public List<ReleaseChange> changes() {
    return changes;
  }

  public UserAccountId publishedBy() {
    return publishedBy;
  }

  public Instant publishedAt() {
    return publishedAt;
  }

  /** The published change set, or {@code null} for the baseline release. */
  public ChangeSetId changeSetId() {
    return changeSetId;
  }
}
