package org.jobsite.taxonomy.domain.model;

import java.util.Objects;

/**
 * A validated change, not yet recorded in a change set: item type, item code ({@code
 * "<listKey>:<code>"} for reference items) and content.
 *
 * @param itemType the item type
 * @param code the item code
 * @param data the content
 */
public record Proposal(TaxonomyItemType itemType, String code, ProposalData data) {

  public Proposal {
    Objects.requireNonNull(itemType, "itemType");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(data, "data");
  }

  public ChangeType changeType() {
    return data.changeType();
  }

  /** Whether this proposal is about the given item. */
  public boolean concerns(TaxonomyItemType type, String itemCode) {
    return itemType == type && code.equals(itemCode);
  }
}
