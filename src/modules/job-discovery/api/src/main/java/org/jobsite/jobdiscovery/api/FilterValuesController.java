package org.jobsite.jobdiscovery.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.application.query.GetFilterValues;
import org.jobsite.jobdiscovery.domain.model.FilterValues;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The values the search filters offer. */
@RestController
@RequestMapping("/api/v1/job-filter-values")
public class FilterValuesController {

  private final QueryBus queries;

  public FilterValuesController(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @GetMapping
  @PublicEndpoint
  public ResponseEntity<?> values(@RequestParam(defaultValue = "EN") String lang) {
    Result<Language> language = JobListingController.language(lang);
    if (!language.isSuccess()) {
      return Failures.of(language.error());
    }
    Result<FilterValues> result = queries.ask(new GetFilterValues(language.value()));
    return ResultResponses.ok(result, Dtos::filterValues);
  }
}
