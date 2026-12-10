package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * TOTP enrollment of the caller (AC-BC01-11). {@code currentCode} is the current TOTP code of the
 * confirmed factor: required for a re-enrollment (MFA enabled, INV-BC01-22, AC-BC01-43), ignored
 * for a first enrollment ({@code null} allowed).
 */
public record EnrollMfaCommand(Actor actor, String currentCode)
    implements Command<MfaEnrollmentView> {

  /** Never prints the code (INV-BC01-14). */
  @Override
  public String toString() {
    return "EnrollMfaCommand[actor=" + actor + ", currentCode=***]";
  }
}
