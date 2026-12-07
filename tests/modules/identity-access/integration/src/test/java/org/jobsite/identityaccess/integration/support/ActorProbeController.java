package org.jobsite.identityaccess.integration.support;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only endpoint that returns what any module sees as the caller: the kernel {@code
 * CurrentUser.actor()} (T-BC01-I12, AC-BC01-32). Public, so a guest request shows the guest actor.
 */
@RestController
public class ActorProbeController {

  public static final String PATH = "/api/v1/test-probe/actor";

  private final CurrentUser currentUser;

  public ActorProbeController(CurrentUser currentUser) {
    this.currentUser = currentUser;
  }

  @GetMapping(PATH)
  @PublicEndpoint
  public Map<String, Object> actor() {
    Actor actor = currentUser.actor();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("type", actor.type().name());
    body.put(
        "userAccountId", actor.userAccountId() == null ? null : actor.userAccountId().toString());
    body.put("roles", actor.roles().stream().map(Role::name).sorted().toList());
    body.put("mfaVerified", actor.mfaVerified());
    return body;
  }

  /** The roles of a probe response. */
  @SuppressWarnings("unchecked")
  public static List<String> roles(Map<String, Object> body) {
    return (List<String>) body.get("roles");
  }
}
