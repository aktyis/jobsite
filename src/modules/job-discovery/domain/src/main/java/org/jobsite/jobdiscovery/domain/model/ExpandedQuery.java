package org.jobsite.jobdiscovery.domain.model;

import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** A keyword query expanded by BC-09; {@code degraded} is the BC-09 flag or our own fallback. */
public record ExpandedQuery(
    List<QueryTerm> terms,
    Set<SkillCode> relatedSkills,
    Set<OccupationCode> relatedOccupations,
    boolean degraded)
    implements ValueObject {

  public ExpandedQuery {
    terms = terms == null ? List.of() : List.copyOf(terms);
    relatedSkills = relatedSkills == null ? Set.of() : Set.copyOf(relatedSkills);
    relatedOccupations = relatedOccupations == null ? Set.of() : Set.copyOf(relatedOccupations);
  }

  /** The fallback: the literal keyword as one EXACT term with weight 1.0, flagged degraded. */
  public static ExpandedQuery fallback(String keywords, Language language) {
    return new ExpandedQuery(
        List.of(new QueryTerm(keywords, language, TermOrigin.EXACT, 1.0)),
        Set.of(),
        Set.of(),
        true);
  }

  /** The literal keyword as one EXACT term, not degraded (alerts match literally). */
  public static ExpandedQuery literal(String keywords, Language language) {
    return new ExpandedQuery(
        List.of(new QueryTerm(keywords, language, TermOrigin.EXACT, 1.0)),
        Set.of(),
        Set.of(),
        false);
  }
}
