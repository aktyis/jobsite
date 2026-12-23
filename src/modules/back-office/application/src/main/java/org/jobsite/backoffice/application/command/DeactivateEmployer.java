package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Deactivates an employer and disables its members. */
public record DeactivateEmployer(EmployerId employerId, String reason, Actor actor)
    implements Command<CompositeAdminActionResult> {}
