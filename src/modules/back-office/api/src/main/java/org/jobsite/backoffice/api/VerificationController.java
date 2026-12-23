package org.jobsite.backoffice.api;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.backoffice.api.dto.DocumentUrlResponse;
import org.jobsite.backoffice.api.dto.NoteRequest;
import org.jobsite.backoffice.api.dto.ReasonRequest;
import org.jobsite.backoffice.application.command.ApproveEmployerVerification;
import org.jobsite.backoffice.application.command.GetVerificationDocumentUrl;
import org.jobsite.backoffice.application.command.MarkEmployerContacted;
import org.jobsite.backoffice.application.command.RejectEmployerVerification;
import org.jobsite.backoffice.application.command.ReturnToManualReview;
import org.jobsite.backoffice.application.command.RevokeEmployerVerification;
import org.jobsite.backoffice.application.query.GetVerificationCase;
import org.jobsite.backoffice.application.query.ListVerificationQueue;
import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The verification officer's queue and decisions (package 12). */
@RestController
@RequestMapping("/api/v1/admin")
public class VerificationController {

  private static final String OFFICER = "hasAnyRole('VERIFICATION_OFFICER','ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public VerificationController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/verification-queue")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> queue(
      @RequestParam(required = false) QueueState state,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new ListVerificationQueue(state, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::queueItem));
  }

  @GetMapping("/verification-queue/{employerId}")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> openCase(@PathVariable UUID employerId) {
    return ResultResponses.ok(
        queries.ask(new GetVerificationCase(new EmployerId(employerId), currentUser.actor())),
        Dtos::verificationCase);
  }

  @GetMapping("/verification-queue/{employerId}/documents/{documentId}/url")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> documentUrl(
      @PathVariable UUID employerId, @PathVariable UUID documentId) {
    return ResultResponses.ok(
        commands.send(
            new GetVerificationDocumentUrl(
                new EmployerId(employerId), new DocumentId(documentId), currentUser.actor())),
        url -> new DocumentUrlResponse(url.toString()));
  }

  @PostMapping("/verification-queue/{employerId}/approval")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> approve(@PathVariable UUID employerId) {
    return AdminResponses.action(
        commands.send(
            new ApproveEmployerVerification(new EmployerId(employerId), currentUser.actor())));
  }

  @PostMapping("/verification-queue/{employerId}/rejection")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> reject(
      @PathVariable UUID employerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new RejectEmployerVerification(
                new EmployerId(employerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  @PostMapping("/verification-queue/{employerId}/contact")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> contact(
      @PathVariable UUID employerId, @RequestBody(required = false) NoteRequest body) {
    return AdminResponses.action(
        commands.send(
            new MarkEmployerContacted(
                new EmployerId(employerId),
                body == null ? null : body.note(),
                currentUser.actor())));
  }

  @PostMapping("/verification-queue/{employerId}/return-to-review")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> returnToReview(@PathVariable UUID employerId) {
    return AdminResponses.action(
        commands.send(new ReturnToManualReview(new EmployerId(employerId), currentUser.actor())));
  }

  @PostMapping("/employers/{employerId}/verification-revocation")
  @PreAuthorize(OFFICER)
  public ResponseEntity<?> revoke(
      @PathVariable UUID employerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new RevokeEmployerVerification(
                new EmployerId(employerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }
}
