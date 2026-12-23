package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** Suspends an approved partner; new imports are refused. */
public record SuspendPartnerCommand(PartnerId id, AdminId adminId, String reason)
    implements Command<Void> {}
