package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.application.Command;

/** Admin deactivation (via BC-14). */
public record DeactivateEmployerCommand(EmployerId id, AdminId adminId, String reason) implements Command<Void> {}
