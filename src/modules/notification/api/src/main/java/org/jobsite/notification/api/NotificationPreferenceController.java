package org.jobsite.notification.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.notification.api.dto.SmsOptInRequest;
import org.jobsite.notification.api.dto.TypePreferenceRequest;
import org.jobsite.notification.api.dto.UnsubscribeRequest;
import org.jobsite.notification.api.dto.UpdatePreferencesRequest;
import org.jobsite.notification.application.command.ChangeSmsOptIn;
import org.jobsite.notification.application.command.Unsubscribe;
import org.jobsite.notification.application.command.UpdateNotificationPreferences;
import org.jobsite.notification.application.query.GetNotificationPreferences;
import org.jobsite.notification.domain.model.EmailFrequency;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.TypePreference;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Preferences, SMS opt-in and the public unsubscribe link (package section 12). */
@RestController
@RequestMapping("/api/v1")
public class NotificationPreferenceController {

  private static final String AUTH = "isAuthenticated()";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public NotificationPreferenceController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/notification-preferences/me")
  @PreAuthorize(AUTH)
  public ResponseEntity<?> get() {
    return ResultResponses.ok(
        queries.ask(new GetNotificationPreferences(currentUser.actor())), v -> v);
  }

  @PutMapping("/notification-preferences/me")
  @PreAuthorize(AUTH)
  public ResponseEntity<?> update(@RequestBody(required = false) UpdatePreferencesRequest body) {
    if (body == null || body.types() == null) {
      throw invalid("types: is required");
    }
    Map<NotificationType, TypePreference> changes = new LinkedHashMap<>();
    for (TypePreferenceRequest t : body.types()) {
      if (t == null) {
        throw invalid("types: an entry is empty");
      }
      NotificationType type = type(t.type());
      if (t.emailEnabled() == null || t.inAppEnabled() == null) {
        throw invalid("types: emailEnabled and inAppEnabled are required");
      }
      changes.put(
          type,
          new TypePreference(t.emailEnabled(), t.inAppEnabled(), frequency(t.emailFrequency())));
    }
    return ResultResponses.ok(
        commands.send(new UpdateNotificationPreferences(currentUser.actor(), changes)), v -> v);
  }

  @PutMapping("/notification-preferences/me/sms-opt-in")
  @PreAuthorize(AUTH)
  public ResponseEntity<Void> smsOptIn(@RequestBody(required = false) SmsOptInRequest body) {
    if (body == null || body.optIn() == null) {
      throw invalid("optIn: is required");
    }
    return ResultResponses.noContent(
        commands.send(new ChangeSmsOptIn(currentUser.actor(), body.optIn())));
  }

  @PostMapping("/notification-unsubscribes")
  @PublicEndpoint
  public ResponseEntity<Void> unsubscribe(@RequestBody(required = false) UnsubscribeRequest body) {
    if (body == null || body.token() == null || body.token().isBlank()) {
      throw new ResultFailureException(NotificationErrors.invalidToken());
    }
    return ResultResponses.noContent(commands.send(new Unsubscribe(body.token())));
  }

  private static NotificationType type(String name) {
    try {
      return NotificationType.valueOf(name);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw new ResultFailureException(NotificationErrors.unknownType(String.valueOf(name)));
    }
  }

  private static EmailFrequency frequency(String name) {
    try {
      return EmailFrequency.valueOf(name);
    } catch (IllegalArgumentException | NullPointerException e) {
      throw invalid("emailFrequency: must be IMMEDIATE or DIGEST");
    }
  }

  private static ResultFailureException invalid(String message) {
    return new ResultFailureException(Error.validation(CommonCodes.VALIDATION_FAILED, message));
  }
}
