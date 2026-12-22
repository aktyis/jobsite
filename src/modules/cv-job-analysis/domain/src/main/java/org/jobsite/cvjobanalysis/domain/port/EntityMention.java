package org.jobsite.cvjobanalysis.domain.port;

import java.util.Objects;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;

/** One entity found in a section with the model's own confidence 0..100. */
public record EntityMention(FieldSection section, String text, int position, int confidence) {
  public EntityMention {
    Objects.requireNonNull(section, "section");
    Objects.requireNonNull(text, "text");
  }
}
