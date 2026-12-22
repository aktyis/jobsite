package org.jobsite.partnerintegration.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.RawPartnerJob;
import org.jobsite.partnerintegration.domain.model.RowOutcome;

/** System command: process one row in its own transaction (K-41, package §14.1 step 4). */
public record ImportPartnerJobCommand(
    PartnerId partnerId, UUID importRunId, RawPartnerJob raw, boolean ignoreUnchangedHash)
    implements Command<RowOutcome> {}
