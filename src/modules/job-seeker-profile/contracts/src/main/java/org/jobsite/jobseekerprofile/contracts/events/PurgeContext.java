package org.jobsite.jobseekerprofile.contracts.events;

/**
 * The module that acknowledges a seeker purge in {@link SeekerDataPurged} (Event Map #46, G-XQ-01).
 * Exactly 7 values; NTF purges without an acknowledgment (G-EV-06).
 */
public enum PurgeContext {
  /** BC-09 cv-job-analysis. */
  CVA,
  /** BC-11 matching. */
  MR,
  /** BC-12 job-discovery. */
  JD,
  /** BC-10 activity-tracking. */
  ACT,
  /** BC-13 application-tracking. */
  APP,
  /** BC-01 identity-access. */
  IAM,
  /** BC-03 document-language. */
  DLS
}
