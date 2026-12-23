package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Opts the caller in or out of non-essential SMS (UC2); opting in needs a verified mobile. */
public record ChangeSmsOptIn(Actor actor, boolean optIn) implements Command<Void> {}
