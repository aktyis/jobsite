package org.jobsite.buildingblocks.infrastructure.messaging;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;
import org.springframework.boot.actuate.endpoint.annotation.WriteOperation;
import org.springframework.boot.actuate.endpoint.web.WebEndpointResponse;

/**
 * Dead-letter tooling (Foundations §6.3 item 8; enabled in the {@code local} and {@code docker}
 * profiles only, ADMIN only):
 *
 * <ul>
 *   <li>{@code GET /actuator/inbox}: DEAD rows per module and handler.
 *   <li>{@code POST /actuator/inbox/{module}/{eventId}/{handler}/replay}: resets a DEAD row to
 *       RECEIVED with {@code attempts = 0}; processing resumes in order.
 * </ul>
 */
@Endpoint(id = "inbox")
public class InboxEndpoint {

  private static final String REPLAY = "replay";

  private final List<ModuleId> modules;
  private final JdbcInboxStore store;
  private final InboxProcessor processor;

  /** Creates the endpoint. */
  public InboxEndpoint(List<ModuleId> modules, JdbcInboxStore store, InboxProcessor processor) {
    this.modules = List.copyOf(modules);
    this.store = Objects.requireNonNull(store, "store");
    this.processor = Objects.requireNonNull(processor, "processor");
  }

  /** DEAD rows per module and handler. */
  @ReadOperation
  public Map<String, Map<String, Long>> deadLetters() {
    Map<String, Map<String, Long>> result = new LinkedHashMap<>();
    modules.forEach(m -> result.put(m.folder(), store.countDeadByHandler(m)));
    return result;
  }

  /** Replays a DEAD row. */
  @WriteOperation
  public WebEndpointResponse<Map<String, Object>> replay(
      @Selector String module,
      @Selector String eventId,
      @Selector String handler,
      @Selector String action) {
    if (!REPLAY.equals(action)) {
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_NOT_FOUND);
    }
    ModuleId moduleId;
    UUID id;
    try {
      moduleId = new ModuleId(module);
      id = UUID.fromString(eventId);
    } catch (IllegalArgumentException e) {
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_BAD_REQUEST);
    }
    if (!modules.contains(moduleId) || !store.replay(moduleId, id, handler)) {
      return new WebEndpointResponse<>(WebEndpointResponse.STATUS_NOT_FOUND);
    }
    processor.wake(moduleId);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("module", moduleId.folder());
    body.put("eventId", id.toString());
    body.put("handler", handler);
    body.put("status", "RECEIVED");
    return new WebEndpointResponse<>(body, WebEndpointResponse.STATUS_OK);
  }
}
