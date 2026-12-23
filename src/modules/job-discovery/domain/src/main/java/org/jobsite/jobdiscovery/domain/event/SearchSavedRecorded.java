package org.jobsite.jobdiscovery.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;

/** A search was saved (becomes the integration event SearchSaved). */
public record SearchSavedRecorded(
    JobSeekerId jobSeekerId, SavedSearchId savedSearchId, Instant occurredAt)
    implements DomainEvent {}
