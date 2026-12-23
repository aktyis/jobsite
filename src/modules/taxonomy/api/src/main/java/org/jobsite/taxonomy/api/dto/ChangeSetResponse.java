package org.jobsite.taxonomy.api.dto;

import java.util.List;
import java.util.UUID;

/** The open change set. */
public record ChangeSetResponse(UUID changeSetId, List<ProposedChangeResponse> proposals) {}
