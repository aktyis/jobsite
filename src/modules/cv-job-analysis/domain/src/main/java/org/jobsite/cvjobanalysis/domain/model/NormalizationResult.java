package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Result of mapping a mention to a taxonomy code; produced by the SkillNormalizer. */
public record NormalizationResult(SkillCode code, ConfidenceScore confidence, MatchKind kind)
    implements ValueObject {

  public NormalizationResult {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(confidence, "confidence");
    Objects.requireNonNull(kind, "kind");
  }
}
