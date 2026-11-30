package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R25: SeekerDataPurged is defined once, in jobseekerprofile.contracts.events. */
@IntegrationEventType(name = "SeekerDataPurged", aggregateType = "JobSeeker")
public record SeekerDataPurged(String aggregateId) implements IntegrationEvent {}
