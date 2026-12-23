package org.jobsite.applicationtracking.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** What the dashboard shows of the job; captured at submission, no seeker data. */
public record JobSummary(String title, Language titleLanguage, String employerName) {

  public JobSummary {
    Objects.requireNonNull(title, "title");
    if (title.isBlank()) {
      throw new IllegalArgumentException("title must not be blank");
    }
    Objects.requireNonNull(titleLanguage, "titleLanguage");
  }
}
