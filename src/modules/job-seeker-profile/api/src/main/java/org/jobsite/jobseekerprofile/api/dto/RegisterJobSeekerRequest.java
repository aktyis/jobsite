package org.jobsite.jobseekerprofile.api.dto;

/** Body of {@code POST /job-seekers}. Enums arrive as text, so a bad value is a field error. */
public record RegisterJobSeekerRequest(
    String firstName,
    String lastName,
    String email,
    String mobile,
    String password,
    String gender,
    String preferredLanguage) {

  @Override
  public String toString() {
    return "RegisterJobSeekerRequest[***]";
  }
}
