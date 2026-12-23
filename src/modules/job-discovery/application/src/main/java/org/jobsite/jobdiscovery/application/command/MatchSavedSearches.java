package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Emits #33 for every saved search a newly published job matches; returns how many. */
public record MatchSavedSearches(JobPostingId job) implements Command<Integer> {}
