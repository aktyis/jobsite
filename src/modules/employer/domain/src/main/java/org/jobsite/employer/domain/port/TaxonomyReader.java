package org.jobsite.employer.domain.port;

import org.jobsite.employer.domain.model.ReferenceList;

/** BC-02 reference lists as BC-05 sees them (package §9.2, XR-47). */
public interface TaxonomyReader {

  /** True if {@code code} is an active value of {@code list}. */
  boolean referenceValueExists(ReferenceList list, String code);
}
