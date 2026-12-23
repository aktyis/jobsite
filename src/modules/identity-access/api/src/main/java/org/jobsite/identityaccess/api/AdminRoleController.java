package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.api.dto.RoleResponse;
import org.jobsite.identityaccess.application.command.AssignRoleCommand;
import org.jobsite.identityaccess.application.command.RevokeRoleCommand;
import org.jobsite.identityaccess.application.query.ListRoles;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN role management (§12, AC-BC01-27). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminRoleController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final IdentityAccessHttp http;

  public AdminRoleController(CommandBus commands, QueryBus queries, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.http = Objects.requireNonNull(http, "http");
  }

  @GetMapping("/roles")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Object> roles(HttpServletRequest request) {
    return http.respond(
        queries.ask(new ListRoles()),
        HttpStatus.OK,
        roles -> roles.stream().map(r -> new RoleResponse(r.name())).toList(),
        request);
  }

  @PutMapping("/user-accounts/{userAccountId}/roles/{role}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Object> assign(
      @PathVariable String userAccountId, @PathVariable String role, HttpServletRequest request) {
    Optional<UserAccountId> target = account(userAccountId);
    if (target.isEmpty()) {
      return http.problem(IdentityAccessErrors.accountNotFound(), request, false);
    }
    Optional<Role> parsed = role(role);
    if (parsed.isEmpty()) {
      return http.problem(IdentityAccessErrors.roleNotAssignable(), request, false);
    }
    return http.respond(
        commands.send(
            new AssignRoleCommand(target.get(), parsed.get(), http.actor().userAccountId())),
        HttpStatus.NO_CONTENT,
        null,
        request);
  }

  @DeleteMapping("/user-accounts/{userAccountId}/roles/{role}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Object> revoke(
      @PathVariable String userAccountId, @PathVariable String role, HttpServletRequest request) {
    Optional<UserAccountId> target = account(userAccountId);
    if (target.isEmpty()) {
      return http.problem(IdentityAccessErrors.accountNotFound(), request, false);
    }
    Optional<Role> parsed = role(role);
    if (parsed.isEmpty()) {
      return http.problem(IdentityAccessErrors.roleNotAssignable(), request, false);
    }
    return http.respond(
        commands.send(
            new RevokeRoleCommand(target.get(), parsed.get(), http.actor().userAccountId())),
        HttpStatus.NO_CONTENT,
        null,
        request);
  }

  private static Optional<UserAccountId> account(String text) {
    try {
      return Optional.of(new UserAccountId(UUID.fromString(text)));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }

  static Optional<Role> role(String text) {
    try {
      return Optional.of(Role.valueOf(text));
    } catch (IllegalArgumentException | NullPointerException e) {
      return Optional.empty();
    }
  }
}
