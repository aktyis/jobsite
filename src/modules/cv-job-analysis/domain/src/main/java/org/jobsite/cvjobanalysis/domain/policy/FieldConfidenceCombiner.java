package org.jobsite.cvjobanalysis.domain.policy;

import java.util.Optional;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;

/** Combines the parser confidence with the normalization confidence of a SKILL field. */
public final class FieldConfidenceCombiner {

  public ConfidenceScore combine(
      ConfidenceScore parser, Optional<NormalizationResult> normalization) {
    if (normalization.isEmpty()) {
      return parser;
    }
    int n = normalization.get().confidence().value();
    return n < parser.value() ? normalization.get().confidence() : parser;
  }
}
