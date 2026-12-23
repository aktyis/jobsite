package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Officer returns the case to manual review. */
public record ReturnToManualReview(EmployerId employerId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
