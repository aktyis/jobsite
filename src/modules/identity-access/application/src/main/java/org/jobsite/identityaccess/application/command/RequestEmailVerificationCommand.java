package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Sends an email verification link to the caller's email (AC-BC01-10). */
public record RequestEmailVerificationCommand(Actor actor) implements Command<Void> {}
