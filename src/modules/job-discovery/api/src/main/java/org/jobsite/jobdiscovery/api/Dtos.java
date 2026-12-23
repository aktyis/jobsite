package org.jobsite.jobdiscovery.api;

import java.util.List;
import org.jobsite.jobdiscovery.api.dto.FilterValueResponse;
import org.jobsite.jobdiscovery.api.dto.FilterValuesResponse;
import org.jobsite.jobdiscovery.api.dto.HomepageJobsResponse;
import org.jobsite.jobdiscovery.api.dto.InterestedJobResponse;
import org.jobsite.jobdiscovery.api.dto.JobCardResponse;
import org.jobsite.jobdiscovery.api.dto.JobDetailResponse;
import org.jobsite.jobdiscovery.api.dto.JobSearchResponse;
import org.jobsite.jobdiscovery.api.dto.SavedSearchResponse;
import org.jobsite.jobdiscovery.api.dto.SeoResponse;
import org.jobsite.jobdiscovery.api.dto.SuggestionResponse;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.FilterValues;
import org.jobsite.jobdiscovery.domain.model.HomepageJobs;
import org.jobsite.jobdiscovery.domain.model.InterestedJobView;
import org.jobsite.jobdiscovery.domain.model.JobDetail;
import org.jobsite.jobdiscovery.domain.model.JobListingCard;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SearchSuggestion;

/** Maps application results to the response DTOs. */
final class Dtos {

  private Dtos() {}

  static JobCardResponse card(JobListingCard c) {
    return new JobCardResponse(
        c.jobPostingId(),
        c.title(),
        c.companyName(),
        c.logoUrl(),
        c.hasVerifiedBadge(),
        c.governorate(),
        c.locality(),
        c.workArrangement(),
        c.contractType(),
        c.salaryMin(),
        c.salaryMax(),
        c.salaryCurrency(),
        c.deadline(),
        c.publishedAt(),
        c.postingSourceType(),
        c.sourceName(),
        c.backlinkUrl(),
        c.matchPercentage());
  }

  static List<JobCardResponse> cards(List<JobListingCard> cards) {
    return cards.stream().map(Dtos::card).toList();
  }

  static JobSearchResponse search(JobSearchResult r, SearchCriteria criteria, int page, int size) {
    return new JobSearchResponse(
        cards(r.items()),
        r.total(),
        page,
        size,
        cards(r.recommendedForYou()),
        r.suggestions().stream().map(Dtos::suggestion).toList(),
        CriteriaMapper.activeFilters(criteria),
        r.matchDegraded(),
        r.expansionDegraded());
  }

  private static SuggestionResponse suggestion(SearchSuggestion s) {
    return new SuggestionResponse(s.type().name(), s.value());
  }

  static JobDetailResponse detail(JobDetail d) {
    JobListingCard c = d.card();
    return new JobDetailResponse(
        c.jobPostingId(),
        c.title(),
        c.companyName(),
        c.logoUrl(),
        c.hasVerifiedBadge(),
        c.governorate(),
        c.locality(),
        c.workArrangement(),
        c.contractType(),
        c.salaryMin(),
        c.salaryMax(),
        c.salaryCurrency(),
        c.deadline(),
        c.publishedAt(),
        c.postingSourceType(),
        c.sourceName(),
        c.backlinkUrl(),
        d.summary(),
        d.skillCodes(),
        d.educationLevel(),
        d.experienceMin(),
        d.experienceMax(),
        d.occupationCode(),
        d.sectorCode(),
        new SeoResponse(d.seo().title(), d.seo().description(), d.seo().canonicalPath()),
        d.schemaOrgJsonLd(),
        d.matchPercentage());
  }

  static HomepageJobsResponse homepage(HomepageJobs h) {
    return new HomepageJobsResponse(cards(h.latest()), cards(h.featured()));
  }

  static FilterValuesResponse filterValues(FilterValues v) {
    return new FilterValuesResponse(
        values(v.governorates()),
        values(v.sectors()),
        values(v.skills()),
        values(v.educationLevels()),
        values(v.contractTypes()),
        values(v.trainings()));
  }

  private static List<FilterValueResponse> values(List<FilterValue> values) {
    return values.stream().map(f -> new FilterValueResponse(f.code(), f.label())).toList();
  }

  static InterestedJobResponse interested(InterestedJobView v) {
    return new InterestedJobResponse(
        v.jobPostingId(),
        v.title(),
        v.companyName(),
        v.status(),
        v.available(),
        v.expired(),
        v.deadline(),
        v.savedAt());
  }

  static SavedSearchResponse savedSearch(SavedSearchView v) {
    return new SavedSearchResponse(
        v.id(),
        v.name(),
        CriteriaMapper.toResponse(v.criteria()),
        v.alertEnabled(),
        v.alertDelivery().name(),
        v.alertsSuspended(),
        v.version());
  }
}
