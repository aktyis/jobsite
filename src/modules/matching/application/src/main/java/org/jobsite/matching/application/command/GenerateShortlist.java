package org.jobsite.matching.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Regenerates the shortlist of a job. */
public record GenerateShortlist(JobPostingId id) implements Command<Optional<Integer>> {}
