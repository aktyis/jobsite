package org.jobsite.partnerintegration.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;

/** System command: the run is COMPLETED with its counts. */
public record CompleteImportRunCommand(
    UUID runId, int totalRows, int accepted, int rejected, int unchanged)
    implements Command<Void> {}
