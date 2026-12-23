package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.util.UUID;

/** A saved search as listed to its owner. */
public record SavedSearchView(
    UUID id,
    String name,
    SearchCriteria criteria,
    boolean alertEnabled,
    AlertDelivery alertDelivery,
    boolean alertsSuspended,
    long version,
    Instant createdAt,
    Instant updatedAt) {}
