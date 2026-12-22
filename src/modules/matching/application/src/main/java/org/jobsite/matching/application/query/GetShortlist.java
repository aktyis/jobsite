package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** The shortlist of a job. */
public record GetShortlist(Actor actor, JobPostingId job) implements Query<ShortlistView> {}
