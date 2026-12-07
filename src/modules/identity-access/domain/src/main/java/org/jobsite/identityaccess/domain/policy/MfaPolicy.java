package org.jobsite.identityaccess.domain.policy;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Role;

/** MFA is mandatory for every administrative role (INV-BC01-09, G-XQ-14); not a setting. */
public final class MfaPolicy {

  private MfaPolicy() {}

  /** Whether the roles require TOTP. */
  public static boolean requiresMfa(Set<Role> roles) {
    return roles.stream().anyMatch(Role::isAdministrative);
  }
}
