package org.jobsite.jobdiscovery.api.dto;

/** A hint shown when a search finds nothing. */
public record SuggestionResponse(String type, String value) {}
