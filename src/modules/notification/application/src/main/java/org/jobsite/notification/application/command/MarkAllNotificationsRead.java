package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Marks all unread in-app items of the caller read; answers how many (UC3). */
public record MarkAllNotificationsRead(Actor actor) implements Command<Integer> {}
