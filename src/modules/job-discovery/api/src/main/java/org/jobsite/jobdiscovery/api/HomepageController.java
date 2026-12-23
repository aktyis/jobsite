package org.jobsite.jobdiscovery.api;

import java.time.Duration;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.jobdiscovery.application.query.GetHomepageJobs;
import org.jobsite.jobdiscovery.domain.model.HomepageJobs;
import org.jobsite.jobdiscovery.domain.model.Viewer;
import org.jobsite.jobdiscovery.domain.service.ViewerResolver;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The homepage jobs: the latest and the featured ones, cacheable for 60 seconds. */
@RestController
@RequestMapping("/api/v1/homepage-jobs")
public class HomepageController {

  private static final CacheControl CACHE =
      CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic();

  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ViewerResolver viewers = new ViewerResolver();

  public HomepageController(QueryBus queries, CurrentUser currentUser) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PublicEndpoint
  public ResponseEntity<?> homepage(@RequestParam(defaultValue = "10") int limit) {
    Viewer viewer = viewers.resolve(currentUser.actor(), null);
    Result<HomepageJobs> result = queries.ask(new GetHomepageJobs(viewer, limit));
    if (!result.isSuccess()) {
      return ResultResponses.ok(result, Dtos::homepage);
    }
    return ResponseEntity.ok().cacheControl(CACHE).body(Dtos.homepage(result.value()));
  }
}
