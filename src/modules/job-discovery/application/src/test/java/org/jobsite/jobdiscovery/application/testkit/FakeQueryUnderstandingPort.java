package org.jobsite.jobdiscovery.application.testkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;
import org.jobsite.jobdiscovery.domain.model.QueryTerm;
import org.jobsite.jobdiscovery.domain.model.TermOrigin;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;

/**
 * Scripted BC-09 port: the expansions are registered per query text (lower case); an unknown query
 * expands to itself only. Can answer a failure or throw. Records the queries asked.
 */
public final class FakeQueryUnderstandingPort implements QueryUnderstandingPort {

  private final Map<String, ExpandedQuery> expansions = new HashMap<>();
  private final List<String> asked = new ArrayList<>();
  private final List<Language> languages = new ArrayList<>();
  private boolean failure;
  private boolean throwing;

  /** {@code query} expands to itself (EXACT 1.0) plus the given extra terms. */
  public FakeQueryUnderstandingPort expand(String query, QueryTerm... extra) {
    return expand(query, Set.of(), Set.of(), false, extra);
  }

  public FakeQueryUnderstandingPort expand(
      String query,
      Set<SkillCode> skills,
      Set<OccupationCode> occupations,
      boolean degraded,
      QueryTerm... extra) {
    List<QueryTerm> terms = new ArrayList<>();
    terms.add(exact(query));
    terms.addAll(List.of(extra));
    expansions.put(
        query.toLowerCase(java.util.Locale.ROOT),
        new ExpandedQuery(terms, skills, occupations, degraded));
    return this;
  }

  public static QueryTerm exact(String text) {
    return new QueryTerm(text, Language.EN, TermOrigin.EXACT, 1.0);
  }

  public static QueryTerm synonym(String text) {
    return new QueryTerm(text, Language.EN, TermOrigin.SYNONYM, 0.7);
  }

  public static QueryTerm translation(String text, Language language) {
    return new QueryTerm(text, language, TermOrigin.TRANSLATION, 0.7);
  }

  public void failWithUnavailable() {
    failure = true;
  }

  public void throwing() {
    throwing = true;
  }

  public List<String> asked() {
    return List.copyOf(asked);
  }

  public List<Language> languages() {
    return List.copyOf(languages);
  }

  @Override
  public Result<ExpandedQuery> expand(String query, Language language) {
    asked.add(query);
    languages.add(language);
    if (throwing) {
      throw new IllegalStateException("BC-09 is down (test)");
    }
    if (failure) {
      return Result.failure(
          Error.unavailable("JOB_DISCOVERY_EXPANSION_UNAVAILABLE", "BC-09 did not answer"));
    }
    ExpandedQuery known = expansions.get(query.toLowerCase(java.util.Locale.ROOT));
    return Result.success(
        known != null
            ? known
            : new ExpandedQuery(List.of(exact(query)), Set.of(), Set.of(), false));
  }
}
