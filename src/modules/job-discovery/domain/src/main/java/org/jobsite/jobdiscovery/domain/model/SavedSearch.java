package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.event.SearchSavedRecorded;

/**
 * A named, stored search with an alert setting (package 5.3). The version counts changes made
 * through {@link #update}; the alert-suspension flag is a copy of the seeker's state and does not
 * change the version.
 */
public final class SavedSearch extends AggregateRoot<SavedSearchId> {

  private final JobSeekerId ownerId;
  private final SavedSearchName name;
  private final SearchCriteria criteria;
  private final AlertSetting alert;
  private boolean alertsSuspended;
  private final Instant createdAt;
  private final Instant updatedAt;

  private SavedSearch(
      SavedSearchId id,
      long version,
      JobSeekerId ownerId,
      SavedSearchName name,
      SearchCriteria criteria,
      AlertSetting alert,
      boolean alertsSuspended,
      Instant createdAt,
      Instant updatedAt) {
    super(id, version);
    this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
    this.name = Objects.requireNonNull(name, "name");
    this.criteria = Objects.requireNonNull(criteria, "criteria");
    this.alert = Objects.requireNonNull(alert, "alert");
    this.alertsSuspended = alertsSuspended;
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
  }

  /** A new saved search (version 0); empty criteria are rejected; records {@code SearchSaved}. */
  public static Result<SavedSearch> create(
      SavedSearchId id,
      JobSeekerId ownerId,
      SavedSearchName name,
      SearchCriteria criteria,
      AlertSetting alert,
      boolean alertsSuspended,
      Instant now) {
    if (criteria.isEmpty()) {
      return Result.failure(JobDiscoveryErrors.emptyCriteria());
    }
    SavedSearch s =
        new SavedSearch(id, 0L, ownerId, name, criteria, alert, alertsSuspended, now, now);
    s.raise(new SearchSavedRecorded(ownerId, id, now));
    return Result.success(s);
  }

  /** Rehydrates a stored saved search. */
  public static SavedSearch rehydrate(
      SavedSearchId id,
      long version,
      JobSeekerId ownerId,
      SavedSearchName name,
      SearchCriteria criteria,
      AlertSetting alert,
      boolean alertsSuspended,
      Instant createdAt,
      Instant updatedAt) {
    return new SavedSearch(
        id, version, ownerId, name, criteria, alert, alertsSuspended, createdAt, updatedAt);
  }

  /** NOT_OWNER unless the seeker owns the saved search. */
  public Result<Void> assertOwner(JobSeekerId seeker) {
    return ownerId.equals(seeker)
        ? Result.success()
        : Result.failure(JobDiscoveryErrors.notOwner());
  }

  /**
   * The edited saved search: new name, criteria and alert setting, version + 1, creation time and
   * suspension flag kept. Empty criteria are rejected.
   */
  public Result<SavedSearch> update(
      SavedSearchName newName, SearchCriteria newCriteria, AlertSetting newAlert, Instant now) {
    if (newCriteria.isEmpty()) {
      return Result.failure(JobDiscoveryErrors.emptyCriteria());
    }
    return Result.success(
        new SavedSearch(
            id(),
            version() + 1,
            ownerId,
            newName,
            newCriteria,
            newAlert,
            alertsSuspended,
            createdAt,
            now));
  }

  /** Copy of the seeker's alert state: suspended. No version change, no event. */
  public void suspendAlerts() {
    alertsSuspended = true;
  }

  /** Copy of the seeker's alert state: resumed. */
  public void resumeAlerts() {
    alertsSuspended = false;
  }

  public JobSeekerId ownerId() {
    return ownerId;
  }

  public SavedSearchName name() {
    return name;
  }

  public SearchCriteria criteria() {
    return criteria;
  }

  public AlertSetting alert() {
    return alert;
  }

  public boolean alertsSuspended() {
    return alertsSuspended;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant updatedAt() {
    return updatedAt;
  }
}
