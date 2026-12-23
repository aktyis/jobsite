package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/** Edits a saved search; {@code expectedVersion} is the optimistic lock. */
public record UpdateSavedSearch(
    JobSeekerId owner,
    SavedSearchId id,
    String name,
    SearchCriteria criteria,
    boolean alertEnabled,
    AlertDelivery delivery,
    long expectedVersion)
    implements Command<Void> {}
