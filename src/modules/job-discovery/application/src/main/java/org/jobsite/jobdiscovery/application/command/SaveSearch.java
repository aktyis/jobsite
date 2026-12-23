package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/** US-08: stores the current search under a name. */
public record SaveSearch(
    JobSeekerId owner,
    String name,
    SearchCriteria criteria,
    boolean alertEnabled,
    AlertDelivery delivery)
    implements Command<SavedSearchId> {}
