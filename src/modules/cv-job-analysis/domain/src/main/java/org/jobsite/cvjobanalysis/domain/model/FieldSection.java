package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.ValueObject;

/** BC-09 vocabulary: FieldSection. */
public enum FieldSection implements ValueObject {
  PERSONAL,
  CONTACT,
  EDUCATION,
  EXPERIENCE,
  SKILL,
  CERTIFICATION,
  ACHIEVEMENT
}
