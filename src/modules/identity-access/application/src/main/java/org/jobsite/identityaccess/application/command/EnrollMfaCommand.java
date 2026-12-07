package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Voluntary TOTP enrollment of the caller (AC-BC01-11). */
public record EnrollMfaCommand(Actor actor) implements Command<MfaEnrollmentView> {}
