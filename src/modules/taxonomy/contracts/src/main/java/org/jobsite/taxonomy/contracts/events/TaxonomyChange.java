package org.jobsite.taxonomy.contracts.events;

/**
 * One change of a taxonomy release, carried by {@link TaxonomyUpdated} (#36).
 *
 * @param itemType kind of item
 * @param code item code; for {@link TaxonomyItemType#REFERENCE_ITEM} {@code "<listKey>:<code>"}
 * @param changeType kind of change
 */
public record TaxonomyChange(TaxonomyItemType itemType, String code, ChangeType changeType) {}
