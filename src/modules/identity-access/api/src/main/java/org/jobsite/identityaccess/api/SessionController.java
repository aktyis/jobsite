package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.api.dto.FirstLoginEnrollmentConfirmationRequest;
import org.jobsite.identityaccess.api.dto.FirstLoginEnrollmentRequest;
import org.jobsite.identityaccess.api.dto.LogInRequest;
import org.jobsite.identityaccess.api.dto.LogInResponse;
import org.jobsite.identityaccess.api.dto.MfaEnrollmentResponse;
import org.jobsite.identityaccess.api.dto.MfaVerificationRequest;
import org.jobsite.identityaccess.api.dto.SessionResponse;
import org.jobsite.identityaccess.application.command.BeginFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.ExtendSessionCommand;
import org.jobsite.identityaccess.application.command.LogInCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.LogOutCommand;
import org.jobsite.identityaccess.application.command.MfaEnrollmentView;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Log-in, MFA steps and the current session (§12, UC2, AC-BC01-09, 11, 12, 16, 37). */
@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final IdentityAccessHttp http;

  public SessionController(CommandBus commands, QueryBus queries, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.http = Objects.requireNonNull(http, "http");
  }

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<Object> logIn(@RequestBody LogInRequest body, HttpServletRequest request) {
    Result<LogInOutcome> outcome =
        commands.send(
            new LogInCommand(
                body.loginName(),
                IdentityAccessHttp.chars(body.password()),
                IdentityAccessHttp.sourceIp(request),
                IdentityAccessHttp.userAgent(request)));
    return http.respond(outcome, HttpStatus.CREATED, SessionController::toResponse, request);
  }

  @PostMapping("/mfa-verifications")
  @PublicEndpoint
  public ResponseEntity<Object> verifyMfa(
      @RequestBody MfaVerificationRequest body, HttpServletRequest request) {
    Result<IssuedTokens> tokens =
        commands.send(new VerifyMfaCodeCommand(body.mfaChallengeToken(), body.code()));
    return http.respond(tokens, HttpStatus.CREATED, SessionController::tokens, request);
  }

  @PostMapping("/mfa-enrollments")
  @PublicEndpoint
  public ResponseEntity<Object> beginEnrollment(
      @RequestBody FirstLoginEnrollmentRequest body, HttpServletRequest request) {
    Result<MfaEnrollmentView> view =
        commands.send(new BeginFirstLoginMfaEnrollmentCommand(body.mfaEnrollmentToken()));
    return http.respond(
        view,
        HttpStatus.CREATED,
        v -> new MfaEnrollmentResponse(v.otpauthUri(), v.secretForManualEntry()),
        request);
  }

  @PostMapping("/mfa-enrollments/confirmations")
  @PublicEndpoint
  public ResponseEntity<Object> confirmEnrollment(
      @RequestBody FirstLoginEnrollmentConfirmationRequest body, HttpServletRequest request) {
    Result<IssuedTokens> tokens =
        commands.send(
            new CompleteFirstLoginMfaEnrollmentCommand(body.mfaEnrollmentToken(), body.code()));
    return http.respond(tokens, HttpStatus.CREATED, SessionController::tokens, request, true);
  }

  @GetMapping("/current")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> current(HttpServletRequest request) {
    Optional<SessionId> session = session();
    if (session.isEmpty()) {
      return http.problem(IdentityAccessErrors.sessionExpired(), request, false);
    }
    Result<SessionView> view = queries.ask(new GetCurrentSession(session.get()));
    return http.respond(view, HttpStatus.OK, SessionController::toResponse, request);
  }

  @PostMapping("/current/extensions")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> extend(HttpServletRequest request) {
    Optional<SessionId> session = session();
    if (session.isEmpty()) {
      return http.problem(IdentityAccessErrors.sessionExpired(), request, false);
    }
    Result<SessionView> view = commands.send(new ExtendSessionCommand(session.get()));
    return http.respond(view, HttpStatus.OK, SessionController::toResponse, request);
  }

  @DeleteMapping("/current")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> logOut(HttpServletRequest request) {
    Optional<SessionId> session = session();
    if (session.isEmpty()) {
      return http.unauthenticated(request);
    }
    return http.respond(
        commands.send(new LogOutCommand(session.get())), HttpStatus.NO_CONTENT, null, request);
  }

  /** The session of the stub {@code sid=} / JWT {@code sid}; a malformed one is unknown. */
  private static Optional<SessionId> session() {
    Optional<String> ref = IdentityAccessHttp.sessionRef();
    if (ref.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(new SessionId(UUID.fromString(ref.get())));
    } catch (IllegalArgumentException e) {
      return Optional.of(new SessionId(new UUID(0L, 0L)));
    }
  }

  static LogInResponse toResponse(LogInOutcome outcome) {
    return switch (outcome) {
      case LogInOutcome.Authenticated a -> tokens(a.tokens());
      case LogInOutcome.MfaRequired m ->
          new LogInResponse(null, null, null, true, m.mfaChallengeToken(), false, null);
      case LogInOutcome.MfaEnrollmentRequired e ->
          new LogInResponse(null, null, null, false, null, true, e.mfaEnrollmentToken());
    };
  }

  static LogInResponse tokens(IssuedTokens t) {
    return new LogInResponse(t.accessToken(), t.idToken(), t.expiresAt(), false, null, false, null);
  }

  static SessionResponse toResponse(SessionView v) {
    return new SessionResponse(
        v.userAccountId().value(),
        v.roles().stream().map(Role::name).sorted().toList(),
        v.idleExpiresAt(),
        v.warnAt());
  }
}
