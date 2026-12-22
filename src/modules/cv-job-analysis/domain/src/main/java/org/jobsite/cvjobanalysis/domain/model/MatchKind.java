package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: MatchKind. */
public enum MatchKind implements ValueObject {
  EXACT_LABEL,
  SYNONYM,
  CROSS_LANGUAGE,
  FUZZY
}
