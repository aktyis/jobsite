package org.jobsite.identityaccess.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccountType;

/**
 * A pending account was activated (INV-BC01-04); published as #45 {@code UserAccountActivated}.
 *
 * @param userAccountId the account
 * @param accountType SEEKER or EMPLOYER
 * @param occurredAt activation time
 */
public record AccountActivated(
    UserAccountId userAccountId, AccountType accountType, Instant occurredAt)
    implements DomainEvent {}
