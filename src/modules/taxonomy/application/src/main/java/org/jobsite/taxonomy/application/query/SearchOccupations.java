package org.jobsite.taxonomy.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.contracts.api.OccupationView;

/** Occupation search by label (BC-02 §10); {@code parent} nullable (§12 {@code ?parent}). */
public record SearchOccupations(
    String q, Language lang, int limit, boolean includeRetired, OccupationCode parent)
    implements Query<List<OccupationView>> {

  public SearchOccupations(String q, Language lang, int limit, boolean includeRetired) {
    this(q, lang, limit, includeRetired, null);
  }
}
