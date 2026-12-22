package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Withdraws one chunk of the live matches of a job. */
public record WithdrawMatchesForJob(JobPostingId id) implements Command<Integer> {}
