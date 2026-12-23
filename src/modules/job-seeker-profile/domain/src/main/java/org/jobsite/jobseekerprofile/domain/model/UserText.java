package org.jobsite.jobseekerprofile.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Free text of the seeker (bio, personal statement), at most 2000 chars. */
public record UserText(String text, Language language) {

  public static final int MAX = 2000;

  public UserText {
    Objects.requireNonNull(text, "text");
  }

  /** {@code null} text gives an empty success; too long is {@code _FIELD_INVALID}. */
  public static Result<UserText> ofNullable(String text, Language language) {
    if (text == null || text.isBlank()) {
      return Result.success(null);
    }
    if (text.length() > MAX) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    return Result.success(new UserText(text, language));
  }
}
