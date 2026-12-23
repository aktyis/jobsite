package org.jobsite.jobdiscovery.api.dto;

/** Body of POST and PUT /saved-searches. */
public record SavedSearchRequest(
    String name, SearchCriteriaRequest criteria, Boolean alertEnabled, String alertDelivery) {}
