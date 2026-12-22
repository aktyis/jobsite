package org.jobsite.cvjobanalysis.domain.port;

import java.util.Objects;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;

/** A section of the analysed text: character range [start, end). */
public record SectionSpan(FieldSection section, int start, int end) {
  public SectionSpan {
    Objects.requireNonNull(section, "section");
  }
}
