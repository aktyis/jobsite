package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;

/** Deletes a saved search of the owner. */
public record DeleteSavedSearch(JobSeekerId owner, SavedSearchId id) implements Command<Void> {}
