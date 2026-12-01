package org.jobsite.taxonomy.contracts.api;

import java.util.List;

/**
 * A reference list.
 *
 * @param key list key
 * @param ordered whether {@link ReferenceItemView#order()} is a rank
 * @param items the items
 */
public record ReferenceListView(
    ReferenceListKey key, boolean ordered, List<ReferenceItemView> items) {}
