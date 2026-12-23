package org.jobsite.backoffice.api;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.backoffice.api.dto.ReasonRequest;
import org.jobsite.backoffice.application.command.BanEmployer;
import org.jobsite.backoffice.application.command.DeactivateEmployer;
import org.jobsite.backoffice.application.command.DeactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReactivateJobSeeker;
import org.jobsite.backoffice.application.command.ReinstateEmployer;
import org.jobsite.backoffice.application.command.TriggerPasswordReset;
import org.jobsite.backoffice.application.command.UnlockAccount;
import org.jobsite.backoffice.application.query.GetAccessHistory;
import org.jobsite.backoffice.application.query.SearchEmployers;
import org.jobsite.backoffice.application.query.SearchJobSeekers;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Account administration and recovery (package 12). */
@RestController
@RequestMapping("/api/v1/admin")
public class AccountController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public AccountController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/job-seekers")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> jobSeekers(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new SearchJobSeekers(status, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::account));
  }

  @PostMapping("/job-seekers/{jobSeekerId}/deactivation")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> deactivateJobSeeker(
      @PathVariable UUID jobSeekerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new DeactivateJobSeeker(
                new JobSeekerId(jobSeekerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  @PostMapping("/job-seekers/{jobSeekerId}/reactivation")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> reactivateJobSeeker(@PathVariable UUID jobSeekerId) {
    return AdminResponses.action(
        commands.send(new ReactivateJobSeeker(new JobSeekerId(jobSeekerId), currentUser.actor())));
  }

  @GetMapping("/employers")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> employers(
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new SearchEmployers(status, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::account));
  }

  @PostMapping("/employers/{employerId}/deactivation")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> deactivateEmployer(
      @PathVariable UUID employerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new DeactivateEmployer(
                new EmployerId(employerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  @PostMapping("/employers/{employerId}/ban")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> banEmployer(
      @PathVariable UUID employerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new BanEmployer(
                new EmployerId(employerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  @PostMapping("/employers/{employerId}/reinstatement")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> reinstateEmployer(@PathVariable UUID employerId) {
    return AdminResponses.action(
        commands.send(new ReinstateEmployer(new EmployerId(employerId), currentUser.actor())));
  }

  @PostMapping("/user-accounts/{userAccountId}/password-reset")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> passwordReset(@PathVariable UUID userAccountId) {
    return AdminResponses.action(
        commands.send(
            new TriggerPasswordReset(new UserAccountId(userAccountId), currentUser.actor())));
  }

  @PostMapping("/user-accounts/{userAccountId}/unlock")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> unlock(@PathVariable UUID userAccountId) {
    return AdminResponses.action(
        commands.send(new UnlockAccount(new UserAccountId(userAccountId), currentUser.actor())));
  }

  @GetMapping("/user-accounts/{userAccountId}/access-history")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> accessHistory(
      @PathVariable UUID userAccountId, @RequestParam(defaultValue = "20") int limit) {
    return ResultResponses.ok(
        queries.ask(
            new GetAccessHistory(new UserAccountId(userAccountId), limit, currentUser.actor())),
        items -> items.stream().map(Dtos::access).toList());
  }
}
