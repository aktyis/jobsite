package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;

/** Own #18: queue the ALL re-rank task. */
public record ScheduleFullRecalculation() implements Command<Void> {}
