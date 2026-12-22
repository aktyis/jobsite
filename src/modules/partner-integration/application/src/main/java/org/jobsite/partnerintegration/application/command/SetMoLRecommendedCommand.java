package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** FR-97: sets or clears the Ministry recommendation. */
public record SetMoLRecommendedCommand(PartnerId id, AdminId adminId, boolean recommended)
    implements Command<Void> {}
