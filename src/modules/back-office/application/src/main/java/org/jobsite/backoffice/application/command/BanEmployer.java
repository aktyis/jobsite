package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Bans an employer and disables its members. */
public record BanEmployer(EmployerId employerId, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
