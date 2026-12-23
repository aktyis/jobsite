package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Result of the language model; {@code dominantLanguage} is null when the language is unsupported.
 */
public record LanguageAnalysis(
    Language dominantLanguage, List<SectionSpan> sections, List<EntityMention> mentions) {
  public LanguageAnalysis {
    sections = List.copyOf(sections);
    mentions = List.copyOf(mentions);
  }
}
