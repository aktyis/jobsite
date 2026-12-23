package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Officer approves the open verification case (BC-05). */
public record ApproveEmployerVerification(EmployerId employerId, Actor actor)
    implements Command<CompositeAdminActionResult> {}
