package org.jobsite.notification.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The number of unread, not deleted in-app items of the caller (UC3). */
public record CountUnread(Actor actor) implements Query<Long> {}
