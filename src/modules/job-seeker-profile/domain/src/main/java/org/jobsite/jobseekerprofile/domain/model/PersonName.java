package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;

/** First and last name, both non-blank and at most 100 chars. */
public record PersonName(String firstName, String lastName) {

  public PersonName {
    Objects.requireNonNull(firstName, "firstName");
    Objects.requireNonNull(lastName, "lastName");
  }

  /** Validates both parts; {@code _INVALID_NAME} otherwise. */
  public static Result<PersonName> of(String first, String last) {
    if (!valid(first) || !valid(last)) {
      return Result.failure(JobSeekerProfileErrors.invalidName());
    }
    return Result.success(new PersonName(first.strip(), last.strip()));
  }

  private static boolean valid(String s) {
    return s != null && !s.isBlank() && s.strip().length() <= 100;
  }

  @Override
  public String toString() {
    return "PersonName[***]";
  }
}
