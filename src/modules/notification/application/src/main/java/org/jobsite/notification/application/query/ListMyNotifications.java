package org.jobsite.notification.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.notification.domain.model.InAppNotificationView;

/** The caller's notification center, newest first (UC3). */
public record ListMyNotifications(
    Actor actor, Boolean unreadOnly, int page, int size, Language language)
    implements Query<Page<InAppNotificationView>> {}
