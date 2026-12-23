package org.jobsite.identityaccess.domain.model;

/** Why a {@link UserSession} ended. */
public enum SessionEndReason {
  LOGOUT,
  IDLE_TIMEOUT,
  REVOKED
}
