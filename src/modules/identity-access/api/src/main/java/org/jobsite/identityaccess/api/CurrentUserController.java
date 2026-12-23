package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.identityaccess.api.dto.ChangePasswordRequest;
import org.jobsite.identityaccess.api.dto.MfaConfirmationRequest;
import org.jobsite.identityaccess.api.dto.MfaEnrollmentResponse;
import org.jobsite.identityaccess.api.dto.MfaEnrollmentStartRequest;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.EnrollMfaCommand;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own password and MFA enrollment (§12, AC-BC01-11, 13). */
@RestController
@RequestMapping("/api/v1/users/me")
public class CurrentUserController {

  private final CommandBus commands;
  private final IdentityAccessHttp http;

  public CurrentUserController(CommandBus commands, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.http = Objects.requireNonNull(http, "http");
  }

  @PutMapping("/password")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> changePassword(
      @RequestBody ChangePasswordRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(
            new ChangePasswordCommand(
                http.actor(),
                IdentityAccessHttp.chars(body.currentPassword()),
                IdentityAccessHttp.chars(body.newPassword()),
                IdentityAccessHttp.sessionRef().orElse(null))),
        HttpStatus.NO_CONTENT,
        null,
        request);
  }

  @PostMapping("/mfa-enrollments")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> enroll(
      @RequestBody(required = false) MfaEnrollmentStartRequest body, HttpServletRequest request) {
    String currentCode = body == null ? null : body.currentCode();
    return http.respond(
        commands.send(new EnrollMfaCommand(http.actor(), currentCode)),
        HttpStatus.CREATED,
        v -> new MfaEnrollmentResponse(v.otpauthUri(), v.secretForManualEntry()),
        request,
        true);
  }

  @PostMapping("/mfa-enrollments/confirmations")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<Object> confirm(
      @RequestBody MfaConfirmationRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(new ConfirmMfaEnrollmentCommand(http.actor(), body.code())),
        HttpStatus.NO_CONTENT,
        null,
        request,
        true);
  }
}
