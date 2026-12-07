package org.jobsite.identityaccess.domain.model;

/**
 * Kind of account inside the domain (mirrors {@code contracts.events.AccountType}; the domain does
 * not see the contracts, R1).
 */
public enum AccountType {
  SEEKER,
  EMPLOYER,
  STAFF
}
