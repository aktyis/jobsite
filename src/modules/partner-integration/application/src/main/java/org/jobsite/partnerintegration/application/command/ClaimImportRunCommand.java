package org.jobsite.partnerintegration.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.partnerintegration.domain.model.ClaimedImportRun;

/** System command of the worker: claims a stuck run to reclaim, else the oldest queued run. */
public record ClaimImportRunCommand() implements Command<Optional<ClaimedImportRun>> {}
