package org.jobsite.employer.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Contact data of an employer; never published in events (INV-13). */
public record ContactInfo(EmailAddress email, MobileNumber mobile) implements ValueObject {

  public ContactInfo {
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(mobile, "mobile");
  }
}
