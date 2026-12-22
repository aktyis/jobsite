package org.jobsite.jobposting.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;

public record AdminStatusHistoryQuery(JobPostingId id)
    implements Query<List<JobPostingStatusChangeView>> {}
