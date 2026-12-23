package org.jobsite.cvjobanalysis.domain.port;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Plain text of a stored document; the language hint may be null. */
public record ExtractedText(String text, Language languageHint) {
  public ExtractedText {
    Objects.requireNonNull(text, "text");
  }
}
