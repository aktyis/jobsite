package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;

/** The unsubscribe link of an email: switches that type's email off (UC2, GUEST). */
public record Unsubscribe(String token) implements Command<Void> {}
