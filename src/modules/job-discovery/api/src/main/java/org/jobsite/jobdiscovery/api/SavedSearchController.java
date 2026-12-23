package org.jobsite.jobdiscovery.api;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.api.dto.SavedSearchRequest;
import org.jobsite.jobdiscovery.api.dto.SavedSearchResponse;
import org.jobsite.jobdiscovery.application.command.DeleteSavedSearch;
import org.jobsite.jobdiscovery.application.command.SaveSearch;
import org.jobsite.jobdiscovery.application.command.UpdateSavedSearch;
import org.jobsite.jobdiscovery.application.query.ListSavedSearches;
import org.jobsite.jobdiscovery.domain.model.AlertDelivery;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchView;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Saved searches of the signed-in seeker (US-08). {@code If-Match} carries the plain version. */
@RestController
@RequestMapping("/api/v1/saved-searches")
public class SavedSearchController {

  private static final String ROLE = "hasRole('JOB_SEEKER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public SavedSearchController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> list() {
    return ResultResponses.ok(
        views(), v -> v.stream().<SavedSearchResponse>map(Dtos::savedSearch).toList());
  }

  @PostMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> create(@RequestBody SavedSearchRequest body) {
    Result<Parsed> parsed = parse(body);
    if (!parsed.isSuccess()) {
      return Failures.of(parsed.error());
    }
    Parsed p = parsed.value();
    Result<SavedSearchId> saved =
        commands.send(
            new SaveSearch(seeker(), p.name(), p.criteria(), p.alertEnabled(), p.delivery()));
    return ResultResponses.created(
        saved,
        id -> URI.create("/api/v1/saved-searches/" + id.value()),
        id -> response(id.value()));
  }

  @PutMapping("/{id}")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> update(
      @PathVariable UUID id,
      @RequestHeader(value = "If-Match", required = false) String ifMatch,
      @RequestBody SavedSearchRequest body) {
    Result<Parsed> parsed = parse(body);
    Result<Long> version = version(ifMatch);
    if (!parsed.isSuccess()) {
      return Failures.of(parsed.error());
    }
    if (!version.isSuccess()) {
      return Failures.of(version.error());
    }
    Parsed p = parsed.value();
    Result<Void> updated =
        commands.send(
            new UpdateSavedSearch(
                seeker(),
                new SavedSearchId(id),
                p.name(),
                p.criteria(),
                p.alertEnabled(),
                p.delivery(),
                version.value()));
    return ResultResponses.ok(updated, v -> response(id));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> delete(@PathVariable UUID id) {
    return ResultResponses.noContent(
        commands.send(new DeleteSavedSearch(seeker(), new SavedSearchId(id))));
  }

  private SavedSearchResponse response(UUID id) {
    List<SavedSearchView> views = views().value();
    return views.stream()
        .filter(v -> v.id().equals(id))
        .findFirst()
        .map(Dtos::savedSearch)
        .orElseThrow(() -> new IllegalStateException("saved search vanished after commit"));
  }

  private Result<List<SavedSearchView>> views() {
    return queries.ask(new ListSavedSearches(seeker()));
  }

  private JobSeekerId seeker() {
    return JobSeekerId.forUserAccount(currentUser.actor().userAccountId());
  }

  private record Parsed(
      String name, SearchCriteria criteria, boolean alertEnabled, AlertDelivery delivery) {}

  private static Result<Parsed> parse(SavedSearchRequest body) {
    if (body == null) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("A body is required."));
    }
    Result<SearchCriteria> criteria = CriteriaMapper.toCriteria(body.criteria());
    if (!criteria.isSuccess()) {
      return Result.failure(criteria.error());
    }
    AlertDelivery delivery;
    try {
      delivery =
          body.alertDelivery() == null || body.alertDelivery().isBlank()
              ? AlertDelivery.IMMEDIATE
              : AlertDelivery.valueOf(body.alertDelivery().strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("The alert delivery is not known."));
    }
    return Result.success(
        new Parsed(
            body.name(),
            criteria.value(),
            body.alertEnabled() == null || body.alertEnabled(),
            delivery));
  }

  private static Result<Long> version(String ifMatch) {
    if (ifMatch == null || ifMatch.isBlank()) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("If-Match is required."));
    }
    String v = ifMatch.strip();
    if (v.startsWith("W/")) {
      v = v.substring(2);
    }
    v = v.replace("\"", "");
    try {
      return Result.success(Long.parseLong(v));
    } catch (NumberFormatException e) {
      return Result.failure(JobDiscoveryErrors.invalidCriteria("If-Match must be the version."));
    }
  }
}
