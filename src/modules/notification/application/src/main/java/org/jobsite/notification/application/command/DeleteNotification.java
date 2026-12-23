package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.InAppNotificationId;

/** Soft-deletes one of the caller's in-app items (UC3). */
public record DeleteNotification(Actor actor, InAppNotificationId id) implements Command<Void> {}
