package org.jobsite.jobposting.application.query;

import java.util.Set;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.model.JobPostingStatus;

public record ListJobPostingsQuery(
    Actor actor, Set<JobPostingStatus> statuses, PostingSourceType source, int page, int size)
    implements Query<Page<JobPostingSummaryView>> {}
