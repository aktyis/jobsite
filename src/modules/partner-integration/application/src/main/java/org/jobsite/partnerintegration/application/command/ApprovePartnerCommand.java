package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Approves a MoL-recommended partner; publishes #34. */
public record ApprovePartnerCommand(PartnerId id, AdminId adminId) implements Command<Void> {}
