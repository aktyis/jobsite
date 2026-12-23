package org.jobsite.partnerintegration.domain.model;

/**
 * The standard job fields a partner column can be mapped to (package §5.1): one per {@code
 * CanonicalJobPosting} component, with the location split into governorate and locality.
 */
public enum StandardField {
  TITLE,
  DESCRIPTION,
  IN_LANGUAGE,
  DATE_POSTED,
  VALID_THROUGH,
  EMPLOYMENT_TYPE,
  HIRING_ORGANIZATION_NAME,
  JOB_LOCATION_GOVERNORATE,
  JOB_LOCATION_LOCALITY,
  JOB_LOCATION_TYPE,
  OCCUPATIONAL_CATEGORY,
  SKILLS,
  EDUCATION_REQUIREMENTS,
  EXPERIENCE_MIN_YEARS,
  EXPERIENCE_MAX_YEARS,
  BASE_SALARY_MIN,
  BASE_SALARY_MAX,
  SALARY_CURRENCY,
  TOTAL_JOB_OPENINGS,
  URL,
  IDENTIFIER
}
