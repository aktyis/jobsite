package org.jobsite.backoffice.api;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.backoffice.application.query.ListAdminFollowUps;
import org.jobsite.backoffice.application.query.SearchAuditEntries;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AuditFilter;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The audit log is read-only (INV-BC14-02): GET only, and every other method on its paths is an
 * explicit 405. Also the follow-up list of Q-SAGA-03.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AuditController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final QueryBus queries;
  private final CurrentUser currentUser;

  public AuditController(QueryBus queries, CurrentUser currentUser) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/audit-entries")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> search(
      @RequestParam(required = false) UUID adminId,
      @RequestParam(required = false) AdminAction action,
      @RequestParam(required = false) AuditTargetType targetType,
      @RequestParam(required = false) String targetId,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
          Instant to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    AuditFilter filter =
        new AuditFilter(
            adminId == null ? null : new AdminId(adminId), action, targetType, targetId, from, to);
    return ResultResponses.ok(
        queries.ask(new SearchAuditEntries(filter, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::audit));
  }

  /** No PUT, PATCH, DELETE or POST on the audit log. */
  @RequestMapping(
      value = {"/audit-entries", "/audit-entries/{id}"},
      method = {RequestMethod.PUT, RequestMethod.PATCH, RequestMethod.DELETE, RequestMethod.POST})
  @PreAuthorize(ADMIN)
  public ResponseEntity<Void> immutable() {
    throw new BackOfficeProblemException(
        HttpStatus.METHOD_NOT_ALLOWED,
        Error.invalidState(CommonCodes.METHOD_NOT_ALLOWED, "Audit entries cannot be changed."));
  }

  @GetMapping("/follow-ups")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> followUps(
      @RequestParam(required = false) FollowUpStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new ListAdminFollowUps(status, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::followUp));
  }
}
