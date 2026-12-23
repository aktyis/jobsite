package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /password-resets} (§12). */
public record PasswordResetConfirmationRequest(String loginName, String code, String newPassword) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "PasswordResetConfirmationRequest[***]";
  }
}
