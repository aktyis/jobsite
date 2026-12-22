package org.jobsite.partnerintegration.domain.model;

/** State of a data mapping version (package §5.3): DRAFT to ACTIVE to RETIRED only. */
public enum MappingState {
  DRAFT,
  ACTIVE,
  RETIRED
}
