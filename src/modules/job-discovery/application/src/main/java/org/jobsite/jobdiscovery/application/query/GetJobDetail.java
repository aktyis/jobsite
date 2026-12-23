package org.jobsite.jobdiscovery.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.domain.model.JobDetail;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** US-01: the detail page of one open job. */
public record GetJobDetail(JobPostingId id, Viewer viewer, Language uiLanguage)
    implements Query<JobDetail> {}
