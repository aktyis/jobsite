package org.jobsite.taxonomy.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** The occupation hierarchy as seen by INV-BC02-06 (published and/or draft occupations). */
public interface OccupationGraph {

  boolean exists(OccupationCode code);

  Optional<OccupationCode> parentOf(OccupationCode code);
}
