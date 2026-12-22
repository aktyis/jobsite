package org.jobsite.jobposting.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingView;

public record FindJobPostingViewQuery(JobPostingId id) implements Query<Optional<JobPostingView>> {}
