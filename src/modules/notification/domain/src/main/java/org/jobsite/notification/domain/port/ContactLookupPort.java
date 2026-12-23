package org.jobsite.notification.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.RecipientContact;

/** Contact data of a user from BC-01, read at send time. Empty if unknown or purged. */
public interface ContactLookupPort {

  Result<Optional<RecipientContact>> find(UserAccountId id);
}
