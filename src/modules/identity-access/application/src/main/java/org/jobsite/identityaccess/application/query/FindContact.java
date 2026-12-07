package org.jobsite.identityaccess.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.ContactDetails;

/** Contact details for BC-15; empty for unknown or PURGED (INV-BC01-21). */
public record FindContact(UserAccountId userAccountId) implements Query<Optional<ContactDetails>> {}
