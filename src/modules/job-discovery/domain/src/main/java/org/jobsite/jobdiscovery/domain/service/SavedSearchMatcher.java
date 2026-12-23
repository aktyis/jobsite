package org.jobsite.jobdiscovery.domain.service;

import org.jobsite.jobdiscovery.domain.model.SavedSearch;

/** The pure rule of INV-BC12-10 / 14 / 15: when does a saved search alert for a listing? */
public final class SavedSearchMatcher {

  /**
   * Alerts on, neither the saved search nor the seeker suspended, the listing searchable and the
   * owner not purged. The percolator is only a pre-filter; this is the authoritative check.
   */
  public boolean shouldEmit(
      SavedSearch search, boolean seekerSuspended, boolean listingSearchable, boolean ownerPurged) {
    return search.alert().enabled()
        && !search.alertsSuspended()
        && !seekerSuspended
        && listingSearchable
        && !ownerPurged;
  }
}
