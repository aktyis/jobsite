package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** A language with a BC-02 LANGUAGE_LEVEL code. */
public record LanguageProficiency(Language language, String levelCode) implements ValueObject {

  public LanguageProficiency {
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(levelCode, "levelCode");
    if (levelCode.isBlank()) {
      throw new IllegalArgumentException("levelCode must not be blank");
    }
  }
}
