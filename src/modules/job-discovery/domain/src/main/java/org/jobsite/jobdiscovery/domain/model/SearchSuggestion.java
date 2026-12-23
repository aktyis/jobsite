package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** A hint shown when a search finds nothing. */
public record SearchSuggestion(SuggestionType type, String value) implements ValueObject {}
