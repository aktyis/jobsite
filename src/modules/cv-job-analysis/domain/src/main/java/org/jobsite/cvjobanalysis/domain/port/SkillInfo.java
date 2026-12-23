package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.SkillType;

/** A skill of the taxonomy with its label and synonyms per language. */
public record SkillInfo(
    SkillCode code,
    CodeStatus status,
    SkillType type,
    LocalizedText label,
    Map<Language, List<String>> synonyms) {
  public SkillInfo {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(label, "label");
    synonyms = Map.copyOf(synonyms);
  }
}
