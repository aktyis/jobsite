package org.jobsite.cvjobanalysis.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** A search query with its synonyms and cross-language equivalents (the original is first). */
public record ExpandedQuery(
    String originalText,
    Language language,
    List<QueryTerm> terms,
    Set<SkillCode> skillCodes,
    Set<OccupationCode> occupationCodes,
    TaxonomyVersion taxonomyVersion,
    boolean degraded)
    implements ValueObject {

  public ExpandedQuery {
    Objects.requireNonNull(originalText, "originalText");
    Objects.requireNonNull(language, "language");
    terms = List.copyOf(terms);
    skillCodes = Set.copyOf(skillCodes);
    occupationCodes = Set.copyOf(occupationCodes);
    Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
  }
}
