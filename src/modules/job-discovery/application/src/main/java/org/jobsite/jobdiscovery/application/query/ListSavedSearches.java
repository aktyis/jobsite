package org.jobsite.jobdiscovery.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;

/** US-08: the saved searches of a seeker. */
public record ListSavedSearches(JobSeekerId owner) implements Query<List<SavedSearchView>> {}
