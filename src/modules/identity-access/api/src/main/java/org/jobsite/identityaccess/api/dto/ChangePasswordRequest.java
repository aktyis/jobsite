package org.jobsite.identityaccess.api.dto;

/** Body of {@code PUT /users/me/password} (§12). */
public record ChangePasswordRequest(String currentPassword, String newPassword) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "ChangePasswordRequest[***]";
  }
}
