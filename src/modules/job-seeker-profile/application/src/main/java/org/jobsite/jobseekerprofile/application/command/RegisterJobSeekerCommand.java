package org.jobsite.jobseekerprofile.application.command;

import java.util.Arrays;
import java.util.Objects;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.domain.model.Gender;

/** Level 1 registration (US-05). The password array is wiped after the IAM call. */
@SuppressWarnings("ArrayRecordComponent") // seam TS-9: char[] so the password can be wiped
public record RegisterJobSeekerCommand(
    String firstName,
    String lastName,
    String email,
    String mobile,
    char[] password,
    Gender gender,
    Language preferredLanguage)
    implements Command<JobSeekerId> {

  @Override
  public boolean equals(Object o) {
    return o instanceof RegisterJobSeekerCommand c
        && Objects.equals(firstName, c.firstName)
        && Objects.equals(lastName, c.lastName)
        && Objects.equals(email, c.email)
        && Objects.equals(mobile, c.mobile)
        && Arrays.equals(password, c.password)
        && gender == c.gender
        && preferredLanguage == c.preferredLanguage;
  }

  @Override
  public int hashCode() {
    return Objects.hash(email, mobile);
  }

  @Override
  public String toString() {
    return "RegisterJobSeekerCommand[***]";
  }
}
