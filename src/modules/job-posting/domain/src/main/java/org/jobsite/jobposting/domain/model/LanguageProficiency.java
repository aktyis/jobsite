package org.jobsite.jobposting.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

public record LanguageProficiency(Language language, String levelCode) {
  public LanguageProficiency {
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(levelCode, "levelCode");
  }
}
