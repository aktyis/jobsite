package org.jobsite.cvjobanalysis.application.command;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Command;

/** System command (package section 10). */
public record UpdateConfidenceThreshold(String rawValue, Instant changedAt)
    implements Command<Void> {}
