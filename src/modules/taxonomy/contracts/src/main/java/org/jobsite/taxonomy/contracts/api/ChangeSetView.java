package org.jobsite.taxonomy.contracts.api;

import java.util.List;
import java.util.UUID;

/**
 * The open change set.
 *
 * @param changeSetId change set id
 * @param proposals proposed changes
 */
public record ChangeSetView(UUID changeSetId, List<ProposedChangeView> proposals) {}
