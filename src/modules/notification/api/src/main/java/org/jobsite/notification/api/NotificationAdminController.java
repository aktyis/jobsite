package org.jobsite.notification.api;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.notification.api.dto.PreviewRequest;
import org.jobsite.notification.api.dto.RenderedMessageResponse;
import org.jobsite.notification.api.dto.TemplateDetailResponse;
import org.jobsite.notification.api.dto.TemplateResponse;
import org.jobsite.notification.api.dto.UpdateTemplateRequest;
import org.jobsite.notification.application.command.UpdateTemplate;
import org.jobsite.notification.application.query.GetTemplate;
import org.jobsite.notification.application.query.ListTemplates;
import org.jobsite.notification.application.query.PreviewTemplate;
import org.jobsite.notification.application.query.SearchDeliveryLog;
import org.jobsite.notification.domain.model.Channel;
import org.jobsite.notification.domain.model.DeliveryFilter;
import org.jobsite.notification.domain.model.DeliveryStatus;
import org.jobsite.notification.domain.model.NotificationErrors;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.model.TemplateKey;
import org.jobsite.notification.domain.model.TemplateView;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Administration of templates and the delivery log (package section 12; ADMIN with MFA). */
@RestController
@RequestMapping("/api/v1/admin")
public class NotificationAdminController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public NotificationAdminController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/notification-templates")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> list() {
    return ResultResponses.ok(
        queries.ask(new ListTemplates(currentUser.actor())),
        views -> views.stream().map(NotificationAdminController::response).toList());
  }

  @GetMapping("/notification-templates/{templateKey}")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> detail(@PathVariable String templateKey) {
    Result<List<TemplateView>> result =
        queries.ask(new GetTemplate(currentUser.actor(), key(templateKey)));
    return ResultResponses.ok(
        result,
        views ->
            new TemplateDetailResponse(
                templateKey,
                views.get(0).allowedParams().stream().sorted().toList(),
                views.stream().map(NotificationAdminController::response).toList()));
  }

  @PutMapping("/notification-templates/{templateKey}/{channel}/{language}")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> update(
      @PathVariable String templateKey,
      @PathVariable Channel channel,
      @PathVariable Language language,
      @RequestBody(required = false) UpdateTemplateRequest body) {
    if (body == null) {
      throw invalid("body: is required");
    }
    return ResultResponses.ok(
        commands.send(
            new UpdateTemplate(
                currentUser.actor(),
                key(templateKey),
                channel,
                language,
                body.subject(),
                body.body())),
        NotificationAdminController::response);
  }

  @PostMapping("/notification-templates/{templateKey}/{channel}/{language}/preview")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> preview(
      @PathVariable String templateKey,
      @PathVariable Channel channel,
      @PathVariable Language language,
      @RequestBody(required = false) PreviewRequest body) {
    Map<String, String> params = body == null || body.params() == null ? Map.of() : body.params();
    return ResultResponses.ok(
        queries.ask(
            new PreviewTemplate(currentUser.actor(), key(templateKey), channel, language, params)),
        m -> new RenderedMessageResponse(m.subject(), m.body()));
  }

  @GetMapping("/notification-deliveries")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> deliveries(
      @RequestParam(required = false) UUID recipientId,
      @RequestParam(required = false) NotificationType type,
      @RequestParam(required = false) Channel channel,
      @RequestParam(required = false) DeliveryStatus status,
      @RequestParam(required = false) String from,
      @RequestParam(required = false) String to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    DeliveryFilter filter =
        new DeliveryFilter(
            recipientId == null ? null : new UserAccountId(recipientId),
            type,
            channel,
            status,
            instant("from", from),
            instant("to", to));
    return ResultResponses.ok(
        queries.ask(new SearchDeliveryLog(currentUser.actor(), filter, page, size)), p -> p);
  }

  private static TemplateKey key(String name) {
    try {
      return new TemplateKey(name);
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(NotificationErrors.templateNotFound());
    }
  }

  private static Instant instant(String name, String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return Instant.parse(value);
    } catch (DateTimeParseException e) {
      throw invalid(name + ": must be an ISO-8601 instant");
    }
  }

  private static ResultFailureException invalid(String message) {
    return new ResultFailureException(Error.validation(CommonCodes.VALIDATION_FAILED, message));
  }

  private static TemplateResponse response(TemplateView v) {
    return new TemplateResponse(
        v.key().value(),
        v.channel().name(),
        v.language().name(),
        v.subject(),
        v.body(),
        v.allowedParams().stream().sorted(Comparator.naturalOrder()).toList(),
        v.updatedBy() == null ? null : v.updatedBy().value(),
        v.updatedAt());
  }
}
