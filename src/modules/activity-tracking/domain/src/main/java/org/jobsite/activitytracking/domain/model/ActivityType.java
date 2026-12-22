package org.jobsite.activitytracking.domain.model;

/**
 * The 19 recorded activity kinds (package §5.4, P3-BC10-DEFAULTS). Business types are never purged
 * by retention (INV-BC10-06) and are anonymised, not deleted, by a seeker purge (INV-BC10-03).
 */
public enum ActivityType {
  SEEKER_REGISTERED(false),
  ONBOARDING_LEVEL_COMPLETED(false),
  SEEKER_REACTIVATED(false),
  EMPLOYER_REGISTERED(false),
  JOB_PUBLISHED(true),
  JOB_SEARCHED(false),
  JOB_VIEWED(false),
  JOB_SAVED(false),
  SEARCH_SAVED(false),
  MATCH_GENERATED(true),
  SHORTLIST_GENERATED(false),
  CANDIDATE_ADDED_TO_TALENT_POOL(false),
  CANDIDATE_SEARCHED(false),
  PARTNER_ONBOARDED(false),
  JOB_APPLIED(true),
  APPLICATION_STATUS_CHANGED(false),
  CANDIDATE_HIRED(true),
  ACCOUNT_LOCKED(false),
  USER_ACCOUNT_ACTIVATED(false);

  private final boolean business;

  ActivityType(boolean business) {
    this.business = business;
  }

  /** True for the types retention never purges. */
  public boolean business() {
    return business;
  }
}
