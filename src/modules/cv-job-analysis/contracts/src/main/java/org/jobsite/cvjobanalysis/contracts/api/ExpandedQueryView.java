package org.jobsite.cvjobanalysis.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * Result of {@link QueryUnderstanding#expand}.
 *
 * @param originalText the query as given (trimmed)
 * @param language the query language
 * @param terms expansion terms; the first is the EXACT original; at most 20
 * @param skillCodes {@code SkillCode} values recognised in the query
 * @param occupationCodes {@code OccupationCode} values recognised in the query
 * @param taxonomyVersion taxonomy version used
 * @param degraded true if a dependency was skipped
 */
public record ExpandedQueryView(
    String originalText,
    Language language,
    List<QueryTermView> terms,
    List<String> skillCodes,
    List<String> occupationCodes,
    TaxonomyVersion taxonomyVersion,
    boolean degraded) {}
