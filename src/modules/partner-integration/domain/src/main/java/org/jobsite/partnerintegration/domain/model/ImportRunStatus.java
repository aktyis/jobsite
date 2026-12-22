package org.jobsite.partnerintegration.domain.model;

/** Status of an import run. */
public enum ImportRunStatus {
  QUEUED,
  RUNNING,
  COMPLETED,
  FAILED
}
