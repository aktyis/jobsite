package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Reinstates a suspended partner. */
public record ReinstatePartnerCommand(PartnerId id, AdminId adminId) implements Command<Void> {}
