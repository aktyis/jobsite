package org.jobsite.jobdiscovery.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.Viewer;

/** #29: records that a search ran (sent by the API layer after the response). */
public record RecordJobSearched(Viewer viewer, SearchCriteria criteria, int resultCount)
    implements Command<Void> {}
