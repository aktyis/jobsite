package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;

/** Email and mobile of a seeker. */
public record ContactInfo(EmailAddress email, MobileNumber mobile) {

  public ContactInfo {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(mobile, "mobile");
  }
}
