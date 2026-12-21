package org.jobsite.employer.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** A text written by a user in one language (company description). */
public record UserText(String text, Language language) implements ValueObject {

  public UserText {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(language, "language");
  }
}
