package org.jobsite.taxonomy.contracts.api;

/** Reference lists of the taxonomy (XR-47); a new list is a code change. */
public enum ReferenceListKey {
  EDUCATION_LEVEL,
  INDUSTRY,
  COMPANY_SIZE,
  GOVERNORATE,
  LOCALITY,
  /**
   * Language proficiency levels for language requirements (BC-07) and profiles (BC-09). An ordered
   * list: {@code order} is the rank (G2, contracts review CX-04).
   */
  LANGUAGE_LEVEL
}
