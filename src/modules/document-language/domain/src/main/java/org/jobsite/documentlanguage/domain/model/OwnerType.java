package org.jobsite.documentlanguage.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** Kind of document owner (package §2, "Document Owner"). */
public enum OwnerType implements ValueObject {
  JOB_SEEKER,
  EMPLOYER
}
