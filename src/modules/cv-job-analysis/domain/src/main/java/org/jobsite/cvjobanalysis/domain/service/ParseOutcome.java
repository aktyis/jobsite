package org.jobsite.cvjobanalysis.domain.service;

import java.util.List;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Parser result; the dominant language is null when it is unsupported. */
public record ParseOutcome(Language dominantLanguage, List<CandidateField> fields)
    implements ValueObject {
  public ParseOutcome {
    fields = List.copyOf(fields);
  }
}
