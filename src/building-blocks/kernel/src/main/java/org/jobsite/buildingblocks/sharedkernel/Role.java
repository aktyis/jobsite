package org.jobsite.buildingblocks.sharedkernel;

/**
 * The security roles (Foundations §3.7, §8.1; K-45). Spring authority = {@code ROLE_<name>}. No
 * module redefines this enum (ArchUnit R25).
 */
public enum Role {
  GUEST,
  JOB_SEEKER,
  EMPLOYER_OWNER,
  EMPLOYER_RECRUITER,
  ADMIN,
  VERIFICATION_OFFICER,
  CONTENT_EDITOR,
  MATCHING_POLICY_OWNER,
  PARTNER;

  /**
   * {@code true} for the back-office roles ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR and
   * MATCHING_POLICY_OWNER, which need MFA (NFR-22, Foundations §8.4).
   */
  public boolean isAdministrative() {
    return switch (this) {
      case ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER -> true;
      case GUEST, JOB_SEEKER, EMPLOYER_OWNER, EMPLOYER_RECRUITER, PARTNER -> false;
    };
  }
}
