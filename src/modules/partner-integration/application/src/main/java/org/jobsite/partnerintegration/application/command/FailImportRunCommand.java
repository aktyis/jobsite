package org.jobsite.partnerintegration.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;

/** System command: the run is FAILED (the file is unreadable at processing time). */
public record FailImportRunCommand(UUID runId) implements Command<Void> {}
