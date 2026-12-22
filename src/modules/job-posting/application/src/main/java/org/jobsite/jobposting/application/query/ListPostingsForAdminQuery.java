package org.jobsite.jobposting.application.query;

import java.util.Set;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.domain.model.JobPostingStatus;

public record ListPostingsForAdminQuery(Set<JobPostingStatus> statuses, int page, int size)
    implements Query<Page<JobPostingAdminSummary>> {}
