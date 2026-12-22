package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: TermOrigin. */
public enum TermOrigin implements ValueObject {
  EXACT,
  SYNONYM,
  TRANSLATION
}
