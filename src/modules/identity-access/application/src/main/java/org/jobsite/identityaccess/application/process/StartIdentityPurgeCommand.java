package org.jobsite.identityaccess.application.process;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Saga 1 step 3g-i (#8): starts the grace period. Invoked directly by the #8 subscriber inside the
 * inbox transaction (KF-5), never sent on the bus.
 */
public record StartIdentityPurgeCommand(
    UserAccountId userAccountId, UUID causationEventId, UUID correlationId)
    implements Command<Void> {}
