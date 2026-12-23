package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;

/** A reference list with its items (BC-02 §10). */
public record GetReferenceList(ReferenceListKey key, boolean includeRetired)
    implements Query<ReferenceListView> {}
