package org.jobsite.jobdiscovery.api.dto;

import java.util.UUID;

/** A saved search of the signed-in seeker. */
public record SavedSearchResponse(
    UUID id,
    String name,
    SearchCriteriaResponse criteria,
    boolean alertEnabled,
    String alertDelivery,
    boolean alertsSuspended,
    long version) {}
