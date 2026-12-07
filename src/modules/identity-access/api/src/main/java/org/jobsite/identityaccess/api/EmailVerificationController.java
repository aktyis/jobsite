package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.identityaccess.api.dto.EmailVerificationRequest;
import org.jobsite.identityaccess.application.command.RequestEmailVerificationCommand;
import org.jobsite.identityaccess.application.command.VerifyEmailCommand;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Email verification link (§12, AC-BC01-10). */
@RestController
@RequestMapping("/api/v1/email-verifications")
public class EmailVerificationController {

  private final CommandBus commands;
  private final IdentityAccessHttp http;

  public EmailVerificationController(CommandBus commands, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.http = Objects.requireNonNull(http, "http");
  }

  @PostMapping("/requests")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> requestLink(HttpServletRequest request) {
    return http.respond(
        commands.send(new RequestEmailVerificationCommand(http.actor())),
        HttpStatus.ACCEPTED,
        null,
        request);
  }

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<Object> verify(
      @RequestBody EmailVerificationRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(new VerifyEmailCommand(body.token())), HttpStatus.NO_CONTENT, null, request);
  }
}
