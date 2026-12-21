package org.jobsite.jobseekerprofile.domain.model.deletion;

/**
 * The seven modules that must acknowledge a purge (G-XQ-01). The domain cannot use the contract
 * enum (ArchUnit R1/R25), so it keeps its own with the same names in the same order.
 */
public enum DeletionContext {
  CVA,
  MR,
  JD,
  ACT,
  APP,
  IAM,
  DLS
}
