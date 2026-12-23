package org.jobsite.cvjobanalysis.domain.service;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.SkillMention;

/** A field the parser found; {@code mention} is set for SKILL fields only. */
public record CandidateField(
    FieldSection section, String rawValue, ConfidenceScore parserConfidence, SkillMention mention)
    implements ValueObject {
  public CandidateField {
    Objects.requireNonNull(section, "section");
    Objects.requireNonNull(rawValue, "rawValue");
    Objects.requireNonNull(parserConfidence, "parserConfidence");
  }
}
