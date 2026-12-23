package org.jobsite.notification.domain.model;

import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** What a valid unsubscribe token says. */
public record UnsubscribeClaim(UserAccountId userAccountId, NotificationType type) {}
