package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.identityaccess.api.dto.ActivationRequest;
import org.jobsite.identityaccess.api.dto.ResendRequest;
import org.jobsite.identityaccess.application.command.ResendActivationCodeCommand;
import org.jobsite.identityaccess.application.command.VerifyActivationCodeCommand;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Account activation by SMS code (§12, §14.1, AC-BC01-04..07). */
@RestController
@RequestMapping("/api/v1/account-activations")
public class AccountActivationController {

  private final CommandBus commands;
  private final IdentityAccessHttp http;

  public AccountActivationController(CommandBus commands, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.http = Objects.requireNonNull(http, "http");
  }

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<Object> activate(
      @RequestBody ActivationRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(new VerifyActivationCodeCommand(body.mobile(), body.code())),
        HttpStatus.NO_CONTENT,
        null,
        request);
  }

  @PostMapping("/resends")
  @PublicEndpoint
  public ResponseEntity<Object> resend(
      @RequestBody ResendRequest body, HttpServletRequest request) {
    return http.respond(
        commands.send(new ResendActivationCodeCommand(body.mobile())),
        HttpStatus.ACCEPTED,
        null,
        request);
  }
}
