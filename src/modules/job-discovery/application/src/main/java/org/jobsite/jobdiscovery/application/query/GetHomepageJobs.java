package org.jobsite.jobdiscovery.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.jobdiscovery.domain.model.HomepageJobs;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** The latest and the featured jobs of the homepage. */
public record GetHomepageJobs(Viewer viewer, int latestLimit) implements Query<HomepageJobs> {}
