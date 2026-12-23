package org.jobsite.identityaccess.domain.model;

import java.util.Objects;

/**
 * Email and mobile used to log in; both required at creation (package §5.3).
 *
 * @param email the email address
 * @param mobile the mobile number
 */
public record LoginIdentity(EmailAddress email, MobileNumber mobile) {

  public LoginIdentity {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(mobile, "mobile");
  }
}
