package org.jobsite.identityaccess.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Event Map #43 AccountLocked.
 *
 * <p>Published by BC-01 when failed login or MFA attempts reach the lockout threshold.
 *
 * @param userAccountId the locked account
 * @param lockedAt lock time
 */
@IntegrationEventType(name = "AccountLocked", version = 1, aggregateType = "UserAccount")
public record AccountLocked(UserAccountId userAccountId, Instant lockedAt)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return userAccountId.toString();
  }
}
