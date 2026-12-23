package org.jobsite.employer.api.dto;

/** {@code POST /employers} (Step 1). The password is never logged (no toString with it). */
public record RegisterEmployerRequest(
    String companyName,
    String email,
    String mobile,
    String companyId,
    String registrationNumber,
    String vatNumber,
    String password,
    String preferredLanguage) {

  @Override
  public String toString() {
    return "RegisterEmployerRequest[companyId=" + companyId + "]";
  }
}
