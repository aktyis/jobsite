package org.jobsite.identityaccess.domain.policy;

/** Who asks for a role change (INV-BC01-12, INV-BC01-20). */
public enum CallerKind {
  /** Account creation: the initial role(s). */
  PROVISIONING,
  /** An ADMIN through {@code assignRole} / {@code CreateStaffAccount}. */
  ADMIN,
  /** BC-05 through {@code grantEmployerRole} (SYSTEM or employer OWNER). */
  EMPLOYER_MEMBERSHIP
}
