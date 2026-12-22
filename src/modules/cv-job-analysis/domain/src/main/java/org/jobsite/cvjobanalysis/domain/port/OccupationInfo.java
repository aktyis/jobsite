package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** An occupation of the taxonomy with its label and synonyms per language. */
public record OccupationInfo(
    OccupationCode code,
    CodeStatus status,
    LocalizedText label,
    Map<Language, List<String>> synonyms) {
  public OccupationInfo {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(label, "label");
    synonyms = Map.copyOf(synonyms);
  }
}
