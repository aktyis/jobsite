package org.jobsite.jobdiscovery.api.dto;

import java.util.List;

/** The latest and the featured jobs. */
public record HomepageJobsResponse(List<JobCardResponse> latest, List<JobCardResponse> featured) {}
