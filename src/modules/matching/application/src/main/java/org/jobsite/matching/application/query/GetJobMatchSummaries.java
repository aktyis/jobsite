package org.jobsite.matching.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The dashboard of the employer's jobs. */
public record GetJobMatchSummaries(Actor actor) implements Query<List<JobMatchSummary>> {}
