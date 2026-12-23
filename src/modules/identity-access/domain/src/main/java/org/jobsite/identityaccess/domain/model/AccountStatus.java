package org.jobsite.identityaccess.domain.model;

/** Life cycle of a {@link UserAccount} (package §5.2 state machine). */
public enum AccountStatus {
  PENDING_ACTIVATION,
  ACTIVE,
  LOCKED,
  DISABLED,
  PURGE_PENDING,
  PURGED
}
