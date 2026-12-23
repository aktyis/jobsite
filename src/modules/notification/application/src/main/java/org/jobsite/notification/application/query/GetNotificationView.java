package org.jobsite.notification.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.jobsite.notification.domain.model.InAppNotificationView;

/** One in-app item rendered for the live stream (system use). */
public record GetNotificationView(
    UserAccountId recipient, InAppNotificationId id, Language language)
    implements Query<InAppNotificationView> {}
