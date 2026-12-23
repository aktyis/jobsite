package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.notification.domain.model.InAppNotificationId;

/** Marks one of the caller's in-app items read (UC3). */
public record MarkNotificationRead(Actor actor, InAppNotificationId id) implements Command<Void> {}
