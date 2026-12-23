package org.jobsite.notification.domain.model;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * The part of a job posting that notifications need; {@code employerId} is null for partner jobs.
 */
public record JobInfo(
    JobPostingId id, EmployerId employerId, String title, Language titleLanguage) {}
