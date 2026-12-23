package org.jobsite.backoffice.api;

import java.util.Objects;
import org.jobsite.backoffice.api.dto.UpdateSettingRequest;
import org.jobsite.backoffice.application.command.UpdateSystemSetting;
import org.jobsite.backoffice.application.query.GetSystemSetting;
import org.jobsite.backoffice.application.query.ListSystemSettings;
import org.jobsite.backoffice.domain.model.SettingKey;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** System settings (package 12). */
@RestController
@RequestMapping("/api/v1/admin")
public class SettingController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public SettingController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/system-settings")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> list() {
    return ResultResponses.ok(
        queries.ask(new ListSystemSettings(currentUser.actor())),
        settings -> settings.stream().map(Dtos::setting).toList());
  }

  @GetMapping("/system-settings/{settingKey}")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> get(@PathVariable String settingKey) {
    return ResultResponses.ok(
        queries.ask(new GetSystemSetting(key(settingKey), currentUser.actor())),
        Dtos::settingDetail);
  }

  @PutMapping("/system-settings/{settingKey}")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> update(
      @PathVariable String settingKey, @RequestBody(required = false) UpdateSettingRequest body) {
    return AdminResponses.action(
        commands.send(
            new UpdateSystemSetting(
                key(settingKey),
                body == null ? null : body.value(),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  private static SettingKey key(String raw) {
    Result<SettingKey> key = SettingKey.of(raw);
    if (key.isFailure()) {
      throw new ResultFailureException(key.error());
    }
    return key.value();
  }
}
