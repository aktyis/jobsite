package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Triggers a password reset for an account. */
public record TriggerPasswordReset(UserAccountId userAccountId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
