package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.OccupationView;

/** An occupation by code, RETIRED included (BC-02 §10 GetItem(OCCUPATION)). */
public record GetOccupation(String code) implements Query<OccupationView> {}
