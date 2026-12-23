package org.jobsite.jobdiscovery.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.InterestedJobView;

/** US-07: the saved jobs of a seeker. */
public record GetInterestedList(JobSeekerId seeker) implements Query<List<InterestedJobView>> {}
