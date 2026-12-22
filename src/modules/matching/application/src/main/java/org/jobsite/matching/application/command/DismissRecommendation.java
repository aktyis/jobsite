package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The seeker dismissed a recommendation. */
public record DismissRecommendation(Actor actor, JobPostingId job) implements Command<Void> {}
