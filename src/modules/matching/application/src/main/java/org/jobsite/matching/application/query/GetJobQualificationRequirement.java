package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The qualification requirement of a job. */
public record GetJobQualificationRequirement(Actor actor, JobPostingId job)
    implements Query<QualificationRequirementView> {}
