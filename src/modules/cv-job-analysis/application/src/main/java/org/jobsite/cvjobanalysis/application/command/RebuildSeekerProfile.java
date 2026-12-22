package org.jobsite.cvjobanalysis.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** System command (package section 10). */
public record RebuildSeekerProfile(JobSeekerId jobSeekerId, RebuildReason reason)
    implements Command<Optional<Integer>> {}
