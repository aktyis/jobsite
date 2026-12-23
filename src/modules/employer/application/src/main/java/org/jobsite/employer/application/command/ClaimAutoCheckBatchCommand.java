package org.jobsite.employer.application.command;

import java.util.List;
import org.jobsite.buildingblocks.application.Command;

/** Leases the next AUTO_CHECK_PENDING requests for the worker (system, Q-BC05-P03). */
public record ClaimAutoCheckBatchCommand() implements Command<List<ClaimedAutoCheck>> {}
