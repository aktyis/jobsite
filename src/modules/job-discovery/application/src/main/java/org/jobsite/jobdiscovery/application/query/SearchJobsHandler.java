package org.jobsite.jobdiscovery.application.query;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.NonTransactionalQueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.application.JobDiscoverySettings;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;
import org.jobsite.jobdiscovery.domain.model.IndexHit;
import org.jobsite.jobdiscovery.domain.model.IndexSearchResult;
import org.jobsite.jobdiscovery.domain.model.IndexSearchSpec;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingCard;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SeekerViewer;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.policy.SearchCriteriaValidator;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.port.QueryUnderstandingPort;
import org.jobsite.jobdiscovery.domain.service.JobSearchQueryBuilder;
import org.jobsite.jobdiscovery.domain.service.MatchRanker;
import org.jobsite.jobdiscovery.domain.service.NoResultSuggester;

/**
 * US-02 / US-04: validates, expands the keywords (BC-09, degrades to the literal keyword), searches
 * the index, adds BC-11 match percentages for seekers (degrades to none) and suggestions when
 * nothing is found. A query handler cannot publish (K-42): the API layer records #29 afterwards.
 * Nothing that holds the keywords is logged (NFR-39).
 */
public final class SearchJobsHandler
    implements NonTransactionalQueryHandler<SearchJobs, JobSearchResult> {

  /** How many recommendations the result carries. */
  public static final int RECOMMENDED_LIMIT = 5;

  private final JobListingIndex listings;
  private final QueryUnderstandingPort understanding;
  private final MatchLookup matching;
  private final SearchCriteriaValidator validator;
  private final JobSearchQueryBuilder builder;
  private final NoResultSuggester suggester;
  private final MatchRanker ranker;
  private final JobDiscoverySettings settings;

  public SearchJobsHandler(
      JobListingIndex listings,
      QueryUnderstandingPort understanding,
      org.jobsite.jobdiscovery.domain.port.MatchingQueryPort matching,
      SearchCriteriaValidator validator,
      JobSearchQueryBuilder builder,
      NoResultSuggester suggester,
      MatchRanker ranker,
      JobDiscoverySettings settings) {
    this.listings = Objects.requireNonNull(listings, "listings");
    this.understanding = Objects.requireNonNull(understanding, "understanding");
    this.matching = new MatchLookup(matching);
    this.validator = Objects.requireNonNull(validator, "validator");
    this.builder = Objects.requireNonNull(builder, "builder");
    this.suggester = Objects.requireNonNull(suggester, "suggester");
    this.ranker = Objects.requireNonNull(ranker, "ranker");
    this.settings = Objects.requireNonNull(settings, "settings");
  }

  @Override
  public Class<SearchJobs> queryType() {
    return SearchJobs.class;
  }

  @Override
  public Result<JobSearchResult> handle(SearchJobs q) {
    if (!q.page().isValid(settings.maxPageSize())) {
      return Result.failure(
          JobDiscoveryErrors.invalidCriteria(
              "The page must be 0 or more and the size from 1 to " + settings.maxPageSize() + "."));
    }
    Result<SearchCriteria> validated = validator.validate(q.criteria());
    if (!validated.isSuccess()) {
      return Result.failure(validated.error());
    }
    SearchCriteria criteria = validated.value();
    ExpandedQuery expanded = expand(criteria, q.uiLanguage());

    JobSeekerId seeker = q.viewer() instanceof SeekerViewer s ? s.id() : null;
    boolean ranked = seeker != null && q.sort() == SortOrder.RELEVANCE_OR_MATCH;
    int size = q.page().size();
    int offset = q.page().offset();
    IndexSearchSpec spec =
        builder.build(
            criteria, expanded, q.sort(), ranked ? 0 : offset, ranked ? settings.topN() : size);
    Result<IndexSearchResult> found = listings.search(spec);
    if (!found.isSuccess()) {
      return Result.failure(JobDiscoveryErrors.searchUnavailable());
    }
    IndexSearchResult result = found.value();

    boolean matchDegraded = false;
    Map<JobPostingId, Integer> percentages = Map.of();
    List<IndexHit> page = result.hits();
    if (seeker != null) {
      if (!result.hits().isEmpty()) {
        List<JobPostingId> ids =
            result.hits().stream().map(h -> h.document().jobPostingId()).toList();
        Map<JobPostingId, Integer> looked = matching.percentages(seeker, ids);
        if (looked == null) {
          matchDegraded = true;
        } else {
          percentages = looked;
          if (ranked) {
            page = ranker.rank(result.hits(), percentages);
          }
        }
      }
      if (ranked) {
        page = slice(page, offset, size);
      }
    }
    List<JobListingCard> items = cards(page, percentages);

    List<JobListingCard> recommended = List.of();
    if (seeker != null) {
      List<RecommendedJob> recs = matching.recommended(seeker, RECOMMENDED_LIMIT);
      if (recs == null) {
        matchDegraded = true;
      } else {
        recommended = hydrate(recs);
      }
    }
    var suggestions =
        result.total() == 0
            ? suggester.suggest(criteria, expanded)
            : List.<org.jobsite.jobdiscovery.domain.model.SearchSuggestion>of();
    return Result.success(
        new JobSearchResult(
            items,
            result.total(),
            recommended,
            suggestions,
            matchDegraded,
            expanded != null && expanded.degraded()));
  }

  private ExpandedQuery expand(SearchCriteria criteria, Language language) {
    if (criteria.keywords() == null) {
      return null;
    }
    try {
      Result<ExpandedQuery> r = understanding.expand(criteria.keywords(), language);
      if (r.isSuccess()) {
        return r.value();
      }
    } catch (RuntimeException e) {
      // falls through to the literal keyword; nothing with the keywords is logged
    }
    return ExpandedQuery.fallback(criteria.keywords(), language);
  }

  private static List<IndexHit> slice(List<IndexHit> hits, int offset, int size) {
    if (offset >= hits.size()) {
      return List.of();
    }
    return hits.subList(offset, Math.min(hits.size(), offset + size));
  }

  private static List<JobListingCard> cards(List<IndexHit> hits, Map<JobPostingId, Integer> pct) {
    List<JobListingCard> out = new ArrayList<>();
    for (IndexHit h : hits) {
      out.add(h.document().toCard().withMatchPercentage(pct.get(h.document().jobPostingId())));
    }
    return out;
  }

  private List<JobListingCard> hydrate(List<RecommendedJob> recs) {
    if (recs.isEmpty()) {
      return List.of();
    }
    Map<JobPostingId, JobListingDocument> byId = new HashMap<>();
    try {
      for (JobListingDocument d :
          listings.findByIds(recs.stream().map(RecommendedJob::jobPostingId).toList())) {
        byId.put(d.jobPostingId(), d);
      }
    } catch (RuntimeException e) {
      return List.of();
    }
    Map<JobPostingId, JobListingCard> ordered = new LinkedHashMap<>();
    for (RecommendedJob r : recs) {
      JobListingDocument d = byId.get(r.jobPostingId());
      if (d != null && d.searchable()) {
        ordered.putIfAbsent(r.jobPostingId(), d.toCard().withMatchPercentage(r.matchPercentage()));
      }
    }
    return List.copyOf(ordered.values());
  }
}
