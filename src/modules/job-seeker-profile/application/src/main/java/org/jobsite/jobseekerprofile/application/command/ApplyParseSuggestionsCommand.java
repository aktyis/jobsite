package org.jobsite.jobseekerprofile.application.command;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The seeker's decisions on pending suggestions (US-11). */
public record ApplyParseSuggestionsCommand(
    JobSeekerId jobSeekerId,
    List<UUID> accepted,
    List<CorrectedField> corrected,
    List<UUID> rejected)
    implements Command<Void> {}
