package org.jobsite.cvjobanalysis.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChangeSet;

/** System command (package section 10). */
public record ScheduleReNormalization(TaxonomyChangeSet changes) implements Command<Integer> {}
