package org.jobsite.applicationtracking.application.query;

import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The applications of the actor's employer; {@code jobPostingId} and {@code status} optional. */
public record ListEmployerApplications(
    Actor actor, JobPostingId jobPostingId, ApplicationStatus status, int page, int size)
    implements Query<Page<EmployerApplicationView>> {}
