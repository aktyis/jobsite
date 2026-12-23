package org.jobsite.cvjobanalysis.application.command;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;

/** System command (package section 10). */
public record ProcessReNormalizationTask(UUID taskId) implements Command<Void> {}
