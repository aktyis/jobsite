package org.jobsite.notification.api;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.notification.api.dto.MarkedResponse;
import org.jobsite.notification.api.dto.UnreadCountResponse;
import org.jobsite.notification.application.command.DeleteNotification;
import org.jobsite.notification.application.command.MarkAllNotificationsRead;
import org.jobsite.notification.application.command.MarkNotificationRead;
import org.jobsite.notification.application.query.CountUnread;
import org.jobsite.notification.application.query.ListMyNotifications;
import org.jobsite.notification.domain.model.InAppNotificationId;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in user's notification center (package section 12). */
@RestController
@RequestMapping("/api/v1/notifications")
public class InAppNotificationController {

  private static final String AUTH = "isAuthenticated()";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public InAppNotificationController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PreAuthorize(AUTH)
  public ResponseEntity<?> list(
      @RequestParam(required = false) Boolean unreadOnly,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestHeader(value = "Accept-Language", required = false) String acceptLanguage) {
    Paging.check(page, size);
    return ResultResponses.ok(
        queries.ask(
            new ListMyNotifications(
                currentUser.actor(), unreadOnly, page, size, Languages.fromHeader(acceptLanguage))),
        p -> p);
  }

  @GetMapping("/unread-count")
  @PreAuthorize(AUTH)
  public ResponseEntity<?> unreadCount() {
    return ResultResponses.ok(
        queries.ask(new CountUnread(currentUser.actor())), UnreadCountResponse::new);
  }

  @PostMapping("/{notificationId}/read")
  @PreAuthorize(AUTH)
  public ResponseEntity<Void> read(@PathVariable UUID notificationId) {
    return ResultResponses.noContent(
        commands.send(
            new MarkNotificationRead(
                currentUser.actor(), new InAppNotificationId(notificationId))));
  }

  @PostMapping("/read-all")
  @PreAuthorize(AUTH)
  public ResponseEntity<?> readAll() {
    return ResultResponses.ok(
        commands.send(new MarkAllNotificationsRead(currentUser.actor())), MarkedResponse::new);
  }

  @DeleteMapping("/{notificationId}")
  @PreAuthorize(AUTH)
  public ResponseEntity<Void> delete(@PathVariable UUID notificationId) {
    return ResultResponses.noContent(
        commands.send(
            new DeleteNotification(currentUser.actor(), new InAppNotificationId(notificationId))));
  }
}
