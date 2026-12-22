package org.jobsite.cvjobanalysis.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.application.query.ExpandQuery;
import org.jobsite.cvjobanalysis.contracts.api.ExpandedQueryView;
import org.jobsite.cvjobanalysis.contracts.api.QueryTermView;
import org.jobsite.cvjobanalysis.contracts.api.QueryUnderstanding;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.model.QueryTerm;
import org.jobsite.cvjobanalysis.domain.model.TermOrigin;

/** {@link QueryUnderstanding} over the module's query bus; never throws for a slow dependency. */
public final class QueryUnderstandingFacade implements QueryUnderstanding {

  private static final System.Logger LOG =
      System.getLogger(QueryUnderstandingFacade.class.getName());

  private final QueryBus queries;
  private volatile long lastVersion = 1;

  public QueryUnderstandingFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public ExpandedQueryView expand(String queryText, Language language) {
    if (queryText == null || queryText.isBlank() || queryText.strip().length() > 200) {
      throw new IllegalArgumentException("a query is 1 to 200 characters long");
    }
    Objects.requireNonNull(language, "language");
    Result<ExpandedQuery> r;
    try {
      r = queries.ask(new ExpandQuery(queryText, language));
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "query expansion failed: " + e.getClass().getName());
      return fallback(queryText.strip(), language);
    }
    if (r.isFailure()) {
      return fallback(queryText.strip(), language);
    }
    ExpandedQuery q = r.value();
    lastVersion = q.taxonomyVersion().value();
    List<QueryTermView> terms =
        q.terms().stream()
            .map(t -> new QueryTermView(t.text(), t.language(), t.origin().name(), t.weight()))
            .toList();
    return new ExpandedQueryView(
        q.originalText(),
        q.language(),
        terms,
        q.skillCodes().stream().map(c -> c.value()).sorted().toList(),
        q.occupationCodes().stream().map(c -> c.value()).sorted().toList(),
        q.taxonomyVersion(),
        q.degraded());
  }

  private ExpandedQueryView fallback(String text, Language language) {
    QueryTerm exact = new QueryTerm(text, language, TermOrigin.EXACT, 1.0);
    return new ExpandedQueryView(
        text,
        language,
        List.of(new QueryTermView(exact.text(), language, "EXACT", 1.0)),
        List.of(),
        List.of(),
        new TaxonomyVersion(lastVersion),
        true);
  }
}
