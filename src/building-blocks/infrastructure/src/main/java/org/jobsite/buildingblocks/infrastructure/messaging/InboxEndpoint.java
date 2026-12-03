package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;

/**
 * Dead-letter tooling (Foundations §6.3 item 8; questions.md §N Q-SAGA-02). Enabled in every
 * profile. ADMIN with verified MFA only (an administrative role grants no authority without MFA).
 * Outside the developer profiles it is served on the management port only ({@link
 * InboxEndpointGuard}). Every replay attempt is logged with the admin's user account ID.
 *
 * <ul>
 *   <li>{@code GET /actuator/inbox}: DEAD rows per module and handler.
 *   <li>{@code POST /actuator/inbox/{module}/{eventId}/{handler}/replay}: resets a DEAD row to
 *       RECEIVED with {@code attempts = 0}; processing resumes in order.
 * </ul>
 */
@Endpoint(id = "inbox")
public class InboxEndpoint {

  private static final Logger log = LoggerFactory.getLogger(InboxEndpoint.class);

  private static final String REPLAY = "replay";

  private final List<ModuleId> modules;
  private final JdbcInboxStore store;
  private final InboxProcessor processor;
  private final CurrentUser currentUser;

  /** Creates the endpoint. */
  public InboxEndpoint(
      List<ModuleId> modules,
      JdbcInboxStore store,
      InboxProcessor processor,
      CurrentUser currentUser) {
    this.modules = List.copyOf(modules);
    this.store = Objects.requireNonNull(store, "store");
    this.processor = Objects.requireNonNull(processor, "processor");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  /** DEAD rows per module and handler. */
  @ReadOperation
  public Map<String, Map<String, Long>> deadLetters() {
    Map<String, Map<String, Long>> result = new LinkedHashMap<>();
    modules.forEach(m -> result.put(m.folder(), store.countDeadByHandler(m)));
    return result;
  }

  /** Replays a DEAD row; the attempt and its outcome are logged with the admin ID. */
  @WriteOperation
  public WebEndpointResponse<Map<String, Object>> replay(
      @Selector String module,
      @Selector String eventId,
      @Selector String handler,
      @Selector String action) {
    if (!REPLAY.equals(action)) {
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_NOT_FOUND);
    }
    String admin = adminId();
    ModuleId moduleId;
    UUID id;
    try {
      moduleId = new ModuleId(module);
      id = UUID.fromString(eventId);
    } catch (IllegalArgumentException e) {
      logReplay(admin, module, eventId, handler, "BAD_REQUEST");
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_BAD_REQUEST);
    }
    if (!modules.contains(moduleId) || !store.replay(moduleId, id, handler)) {
      logReplay(admin, module, eventId, handler, "NOT_FOUND");
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_NOT_FOUND);
    }
    logReplay(admin, module, eventId, handler, "REPLAYED");
    processor.wake(moduleId);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("module", moduleId.folder());
    body.put("eventId", id.toString());
    body.put("handler", handler);
    body.put("status", "RECEIVED");
    return new WebEndpointResponse<>(body, WebEndpointResponse.STATUS_OK);
  }

  private String adminId() {
    Actor actor = currentUser.actor();
    return actor.userAccountId() == null ? actor.type().name() : actor.userAccountId().toString();
  }

  // Selector values come from the URL path: strip control characters (no log forging).
  private static void logReplay(
      String admin, String module, String eventId, String handler, String outcome) {
    log.info(
        "inbox replay adminId={} module={} eventId={} handler={} outcome={}",
        admin,
        safe(module),
        safe(eventId),
        safe(handler),
        outcome);
  }

  static String safe(String value) {
    return value == null ? null : value.replaceAll("\\p{Cntrl}", "_");
  }
}
