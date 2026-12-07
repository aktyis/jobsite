package org.jobsite.taxonomy.api.dto;

import java.util.List;

/** POST /taxonomy-change-sets/current/synonym-changes. */
public record SynonymChangeRequest(String skillCode, List<TermRequest> synonyms) {}
