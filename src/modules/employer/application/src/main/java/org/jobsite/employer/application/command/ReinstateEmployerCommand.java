package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Admin reinstatement (via BC-14). */
public record ReinstateEmployerCommand(EmployerId id, AdminId adminId) implements Command<Void> {}
