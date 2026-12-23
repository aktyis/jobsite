package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Reinstates an employer and enables its members. */
public record ReinstateEmployer(EmployerId employerId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
