package org.jobsite.taxonomy.api.dto;

import org.jobsite.buildingblocks.sharedkernel.Language;

/** A synonym in a request. */
public record TermRequest(Language language, String term) {}
