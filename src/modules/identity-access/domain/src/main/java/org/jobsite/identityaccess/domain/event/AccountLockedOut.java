package org.jobsite.identityaccess.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * The account reached the lockout threshold (INV-BC01-07); published as #43 {@code AccountLocked}.
 *
 * @param userAccountId the account
 * @param occurredAt lock time
 */
public record AccountLockedOut(UserAccountId userAccountId, Instant occurredAt)
    implements DomainEvent {}
