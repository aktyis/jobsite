package org.jobsite.jobdiscovery.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** US-02, US-04: searches the job listings. */
public record SearchJobs(
    SearchCriteria criteria, SortOrder sort, PageRequest page, Viewer viewer, Language uiLanguage)
    implements Query<JobSearchResult> {}
