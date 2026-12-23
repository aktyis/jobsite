package org.jobsite.jobdiscovery.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.api.dto.SearchCriteriaRequest;
import org.jobsite.jobdiscovery.application.query.GetJobDetail;
import org.jobsite.jobdiscovery.application.query.SearchJobs;
import org.jobsite.jobdiscovery.domain.model.JobDetail;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobSearchResult;
import org.jobsite.jobdiscovery.domain.model.PageRequest;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.model.SortOrder;
import org.jobsite.jobdiscovery.domain.model.Viewer;
import org.jobsite.jobdiscovery.domain.service.ViewerResolver;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public job search and job detail (package 12). Behaviour events are recorded afterwards. */
@RestController
@RequestMapping("/api/v1/job-listings")
public class JobListingController {

  private static final String GUEST_HEADER = "X-Guest-Session-Id";

  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ActivityEmitter activity;
  private final ViewerResolver viewers = new ViewerResolver();

  public JobListingController(QueryBus queries, CurrentUser currentUser, ActivityEmitter activity) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.activity = Objects.requireNonNull(activity, "activity");
  }

  @GetMapping
  @PublicEndpoint
  public ResponseEntity<?> search(
      @RequestParam(required = false) String keywords,
      @RequestParam(required = false) List<String> governorates,
      @RequestParam(required = false) List<String> sectors,
      @RequestParam(required = false) BigDecimal salaryMin,
      @RequestParam(required = false) BigDecimal salaryMax,
      @RequestParam(required = false) List<String> contractTypes,
      @RequestParam(required = false) String postedWithin,
      @RequestParam(required = false) String deadlineBefore,
      @RequestParam(required = false) List<String> skills,
      @RequestParam(required = false) String educationLevel,
      @RequestParam(required = false) List<String> trainings,
      @RequestParam(required = false) Integer experienceMin,
      @RequestParam(required = false) Integer experienceMax,
      @RequestParam(defaultValue = "RELEVANCE_OR_MATCH") String sort,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(defaultValue = "EN") String lang,
      @RequestHeader(value = GUEST_HEADER, required = false) String guestSession) {
    Result<SearchCriteria> criteria =
        CriteriaMapper.toCriteria(
            new SearchCriteriaRequest(
                keywords,
                governorates,
                sectors,
                salaryMin,
                salaryMax,
                contractTypes,
                postedWithin,
                deadlineBefore,
                skills,
                educationLevel,
                trainings,
                experienceMin,
                experienceMax));
    Result<SortOrder> order = sortOrder(sort);
    Result<Language> language = language(lang);
    if (!criteria.isSuccess()) {
      return Failures.of(criteria.error());
    }
    if (!order.isSuccess()) {
      return Failures.of(order.error());
    }
    if (!language.isSuccess()) {
      return Failures.of(language.error());
    }
    Viewer viewer = viewers.resolve(currentUser.actor(), guestSession);
    Result<JobSearchResult> result =
        queries.ask(
            new SearchJobs(
                criteria.value(),
                order.value(),
                new PageRequest(page, size),
                viewer,
                language.value()));
    if (result.isSuccess()) {
      activity.searched(viewer, criteria.value(), result.value().total());
    }
    return ResultResponses.ok(result, r -> Dtos.search(r, criteria.value(), page, size));
  }

  @GetMapping("/{id}")
  @PublicEndpoint
  public ResponseEntity<?> detail(
      @PathVariable UUID id,
      @RequestParam(defaultValue = "EN") String lang,
      @RequestHeader(value = GUEST_HEADER, required = false) String guestSession) {
    Result<Language> language = language(lang);
    if (!language.isSuccess()) {
      return Failures.of(language.error());
    }
    Viewer viewer = viewers.resolve(currentUser.actor(), guestSession);
    JobPostingId job = new JobPostingId(id);
    Result<JobDetail> result = queries.ask(new GetJobDetail(job, viewer, language.value()));
    if (result.isSuccess()) {
      activity.viewed(viewer, job);
    }
    return ResultResponses.ok(result, Dtos::detail);
  }

  static Result<SortOrder> sortOrder(String sort) {
    try {
      return Result.success(SortOrder.valueOf(sort.strip().toUpperCase(Locale.ROOT)));
    } catch (IllegalArgumentException e) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("The sort order is not known."));
    }
  }

  static Result<Language> language(String lang) {
    try {
      return Result.success(Language.valueOf(lang.strip().toUpperCase(Locale.ROOT)));
    } catch (IllegalArgumentException e) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("The language is not known."));
    }
  }
}
