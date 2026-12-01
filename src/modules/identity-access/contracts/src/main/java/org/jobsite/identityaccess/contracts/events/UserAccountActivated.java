package org.jobsite.identityaccess.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.AccountType;

/**
 * Event Map #45 UserAccountActivated.
 *
 * <p>Published by BC-01 when the activation code is verified ({@code VerifyActivationCode}).
 *
 * @param userAccountId the activated account
 * @param accountType SEEKER or EMPLOYER (STAFF accounts are created active)
 * @param activatedAt activation time
 */
@IntegrationEventType(name = "UserAccountActivated", version = 1, aggregateType = "UserAccount")
public record UserAccountActivated(
    UserAccountId userAccountId, AccountType accountType, Instant activatedAt)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return userAccountId.toString();
  }
}
