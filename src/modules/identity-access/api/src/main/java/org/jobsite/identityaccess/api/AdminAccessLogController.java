package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.api.dto.AccessLogEntryResponse;
import org.jobsite.identityaccess.application.query.SearchAccessLog;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessEventType;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN search of the access log (§12, AC-BC01-22). */
@RestController
@RequestMapping("/api/v1/admin/access-log-entries")
public class AdminAccessLogController {

  private final QueryBus queries;
  private final IdentityAccessHttp http;

  public AdminAccessLogController(QueryBus queries, IdentityAccessHttp http) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.http = Objects.requireNonNull(http, "http");
  }

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Object> search(
      @RequestParam(required = false) String userAccountId,
      @RequestParam(required = false) String eventType,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(required = false) String sourceIp,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      HttpServletRequest request) {
    SearchAccessLog query;
    try {
      query =
          new SearchAccessLog(
              blank(userAccountId) ? null : new UserAccountId(UUID.fromString(userAccountId)),
              blank(eventType) ? null : AccessEventType.valueOf(eventType),
              blank(from) ? null : Instant.parse(from),
              blank(to) ? null : Instant.parse(to),
              blank(sourceIp) ? null : sourceIp,
              page,
              size);
    } catch (IllegalArgumentException | DateTimeParseException e) {
      return http.problem(IdentityAccessErrors.invalidQuery("malformed parameter"), request, false);
    }
    return http.respond(
        queries.ask(query), HttpStatus.OK, AdminAccessLogController::toResponse, request);
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  static Page<AccessLogEntryResponse> toResponse(Page<AccessLogEntryView> p) {
    return new Page<>(
        p.items().stream()
            .map(v ->
                new AccessLogEntryResponse(
                    v.entryId(),
                    v.occurredAt(),
                    v.eventType(),
                    v.userAccountId() == null ? null : v.userAccountId().value(),
                    v.actorId() == null ? null : v.actorId().value(),
                    v.sourceIp(),
                    v.outcome(),
                    v.detailCode()))
            .toList(),
        p.page(),
        p.size(),
        p.totalItems());
  }
}
