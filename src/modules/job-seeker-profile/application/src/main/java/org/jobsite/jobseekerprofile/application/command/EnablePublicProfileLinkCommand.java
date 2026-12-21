package org.jobsite.jobseekerprofile.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.PublicField;
import org.jobsite.buildingblocks.application.Command;

/** Creates a new public link with the chosen fields (US-15). */
public record EnablePublicProfileLinkCommand(JobSeekerId jobSeekerId, Set<PublicField> publicFields) implements Command<PublicProfileLinkDto> {}
