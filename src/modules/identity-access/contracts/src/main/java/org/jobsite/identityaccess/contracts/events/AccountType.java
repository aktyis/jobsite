package org.jobsite.identityaccess.contracts.events;

/**
 * Kind of user account (shared by #45 {@link UserAccountActivated} and the {@code IdentityProvider}
 * API).
 *
 * <p>Lives in {@code contracts.events} so that #45 subscribers can use it under R10 (contracts
 * review CX-01). {@code STAFF} is never relevant to #45 subscribers: STAFF accounts are created
 * active and never published as activated. Subscribers filter by equality ({@code accountType ==
 * SEEKER} or {@code == EMPLOYER}).
 */
public enum AccountType {
  SEEKER,
  EMPLOYER,
  STAFF
}
