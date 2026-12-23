package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /sessions} (§12). */
public record LogInRequest(String loginName, String password) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "LogInRequest[***]";
  }
}
