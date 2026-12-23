package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** The job sections of the homepage. */
public record HomepageJobs(List<JobListingCard> latest, List<JobListingCard> featured) {}
