package org.jobsite.identityaccess.api;

import jakarta.servlet.http.HttpServletRequest;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.api.dto.CreateStaffAccountRequest;
import org.jobsite.identityaccess.api.dto.StaffAccountCreatedResponse;
import org.jobsite.identityaccess.application.command.CreateStaffAccountCommand;
import org.jobsite.identityaccess.domain.model.IdentityAccessErrors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** ADMIN creates STAFF accounts (§12, AC-BC01-37). */
@RestController
@RequestMapping("/api/v1/admin/staff-accounts")
public class AdminStaffAccountController {

  private final CommandBus commands;
  private final IdentityAccessHttp http;

  public AdminStaffAccountController(CommandBus commands, IdentityAccessHttp http) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.http = Objects.requireNonNull(http, "http");
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Object> create(
      @RequestBody CreateStaffAccountRequest body, HttpServletRequest request) {
    Set<Role> roles = EnumSet.noneOf(Role.class);
    for (String name : body.roles() == null ? List.<String>of() : body.roles()) {
      Optional<Role> role = AdminRoleController.role(name);
      if (role.isEmpty()) {
        return http.problem(IdentityAccessErrors.roleNotAssignable(), request, false);
      }
      roles.add(role.get());
    }
    Result<Language> language =
        body.preferredLanguage() == null
            ? Result.success(Language.AR)
            : Language.of(body.preferredLanguage());
    if (language.isFailure()) {
      return http.problem(language.error(), request, false);
    }
    return http.respond(
        commands.send(
            new CreateStaffAccountCommand(
                body.email(), body.mobile(), roles, language.value(), http.actor())),
        HttpStatus.CREATED,
        id -> new StaffAccountCreatedResponse(id.value()),
        request);
  }
}
