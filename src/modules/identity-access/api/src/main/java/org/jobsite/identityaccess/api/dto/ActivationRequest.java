package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /account-activations} (§12). */
public record ActivationRequest(String mobile, String code) {

  /** Never prints secrets (INV-BC01-14). */
  @Override
  public String toString() {
    return "ActivationRequest[***]";
  }
}
