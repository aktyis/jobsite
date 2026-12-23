package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Unlocks an account. */
public record UnlockAccount(UserAccountId userAccountId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
