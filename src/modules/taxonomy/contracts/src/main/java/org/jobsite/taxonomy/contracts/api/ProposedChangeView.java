package org.jobsite.taxonomy.contracts.api;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.contracts.events.ChangeType;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;

/**
 * A proposed change in the open change set.
 *
 * @param proposalId proposal id
 * @param itemType kind of item
 * @param code item code
 * @param changeType kind of change
 * @param proposedBy proposing user
 * @param proposedAt proposal time
 */
public record ProposedChangeView(
    UUID proposalId,
    TaxonomyItemType itemType,
    String code,
    ChangeType changeType,
    UserAccountId proposedBy,
    Instant proposedAt) {}
