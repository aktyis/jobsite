package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Raw skill text found in a CV or a job description. */
public record SkillMention(String rawText, Language language, int position) implements ValueObject {

  public static final int MAX_LENGTH = 200;

  public SkillMention {
    Objects.requireNonNull(rawText, "rawText");
    Objects.requireNonNull(language, "language");
    if (rawText.isBlank() || rawText.length() > MAX_LENGTH) {
      throw new IllegalArgumentException("a skill mention is 1 to " + MAX_LENGTH + " characters");
    }
    if (position < 0) {
      throw new IllegalArgumentException("position must be >= 0");
    }
  }

  /** True when the text can be a mention (non-blank, not too long). */
  public static boolean isValidText(String text) {
    return text != null && !text.isBlank() && text.length() <= MAX_LENGTH;
  }
}
