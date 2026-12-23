package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.contracts.api.ExpandedQueryView;
import org.jobsite.cvjobanalysis.contracts.api.QueryTermView;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.QueryTerm;
import org.jobsite.jobdiscovery.domain.model.TermOrigin;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-09 {@link QueryUnderstanding} with a time budget (default 500 ms, INV-BC12-11). Never logs the
 * query text (NFR-39).
 */
public final class QueryUnderstandingAdapter implements QueryUnderstandingPort {

  private static final System.Logger LOG =
      System.getLogger(QueryUnderstandingAdapter.class.getName());

  private final ObjectProvider<QueryUnderstanding> upstream;
  private final BoundedCalls calls;
  private final Duration budget;

  public QueryUnderstandingAdapter(
      ObjectProvider<QueryUnderstanding> upstream, BoundedCalls calls, Duration budget) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
    this.calls = Objects.requireNonNull(calls, "calls");
    this.budget = Objects.requireNonNull(budget, "budget");
  }

  @Override
  public Result<ExpandedQuery> expand(String query, Language language) {
    try {
      ExpandedQueryView view =
          calls.call(budget, () -> upstream.getObject().expand(query, language));
      return Result.success(expanded(view));
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "BC-09 call failed: " + e.getClass().getSimpleName());
      return Result.failure(JobDiscoveryErrors.expansionUnavailable());
    }
  }

  static ExpandedQuery expanded(ExpandedQueryView v) {
    List<QueryTerm> terms = v.terms().stream().map(QueryUnderstandingAdapter::term).toList();
    Set<SkillCode> skills = v.skillCodes().stream().map(SkillCode::new).collect(Collectors.toSet());
    Set<OccupationCode> occupations =
        v.occupationCodes().stream().map(OccupationCode::new).collect(Collectors.toSet());
    return new ExpandedQuery(terms, skills, occupations, v.degraded());
  }

  private static QueryTerm term(QueryTermView t) {
    TermOrigin origin;
    try {
      origin = TermOrigin.valueOf(t.origin());
    } catch (IllegalArgumentException e) {
      origin = TermOrigin.SYNONYM;
    }
    return new QueryTerm(t.text(), t.language(), origin, t.weight());
  }
}
