package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.identityaccess.api.dto.PasswordPolicyResponse;
import org.jobsite.identityaccess.api.dto.PasswordResetConfirmationRequest;
import org.jobsite.identityaccess.api.dto.PasswordResetRequest;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.query.GetPasswordPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Password reset and the public password policy (§12, AC-BC01-13, 14, 17). */
@RestController
@RequestMapping("/api/v1/")
public class PasswordController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final IdentityAccessHttp http;

  public PasswordController(CommandBus commands, QueryBus queries, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.http = Objects.requireNonNull(http, "http");
  }

  /** Always 202 with an empty body, known login name or not (INV-BC01-08). */
  @PostMapping("password-reset-requests")
  @PublicEndpoint
  public ResponseEntity<Object> requestReset(@RequestBody PasswordResetRequest body) {
    commands.send(new RequestPasswordResetCommand(body.loginName()));
    return ResponseEntity.status(HttpStatus.ACCEPTED).build();
  }

  @PostMapping("password-resets")
  @PublicEndpoint
  public ResponseEntity<Object> reset(
      @RequestBody PasswordResetConfirmationRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(
            new ResetPasswordCommand(
                body.loginName(), body.code(), IdentityAccessHttp.chars(body.newPassword()))),
        HttpStatus.NO_CONTENT,
        null,
        request);
  }

  @GetMapping("password-policy")
  @PublicEndpoint
  public ResponseEntity<Object> policy(HttpServletRequest request) {
    return http.respond(
        queries.ask(new GetPasswordPolicy()),
        HttpStatus.OK,
        p ->
            new PasswordPolicyResponse(
                p.minLength(),
                p.requireUpper(),
                p.requireLower(),
                p.requireDigit(),
                p.requireSymbol()),
        request);
  }
}
