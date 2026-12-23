package org.jobsite.identityaccess.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Contact data of an account for BC-15 (BC-01 §9.3). */
public interface ContactLookup {

  /** The contact details; empty if the account is unknown or PURGED (INV-BC01-21). */
  Optional<ContactDetails> findContact(UserAccountId userAccountId);
}
