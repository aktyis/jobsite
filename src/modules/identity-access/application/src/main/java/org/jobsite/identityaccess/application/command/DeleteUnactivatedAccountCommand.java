package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Compensation XR-13a: deletes a PENDING_ACTIVATION account (idempotent). */
public record DeleteUnactivatedAccountCommand(UserAccountId userAccountId)
    implements Command<Void> {}
