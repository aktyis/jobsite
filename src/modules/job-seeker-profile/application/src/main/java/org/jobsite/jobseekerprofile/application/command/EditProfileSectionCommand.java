package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.SectionData;

/** Replaces one profile section (package §10). */
public record EditProfileSectionCommand(
    JobSeekerId jobSeekerId, ProfileSection section, SectionData data) implements Command<Void> {}
