package org.jobsite.kernel.integration.support;

import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.kernel.integration.support.FixtureMessages.AlphaCreateItem;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only controller (K-44): sends AlphaCreateItem through the CommandBus so the test can check
 * that the request's {@code X-Correlation-Id} reaches the MessageContext and the outbox envelope.
 * Returns the new item id as the body.
 */
@RestController
@RequestMapping("/api/v1/kernel-samples")
public class KernelSampleController {

  private final CommandBus commands;

  public KernelSampleController(CommandBus commands) {
    this.commands = commands;
  }

  @PostMapping
  @PublicEndpoint
  public ResponseEntity<String> create() {
    UUID id = UUID.randomUUID();
    Result<UUID> result = commands.send(new AlphaCreateItem(id, "via-http", Mode.SUCCEED));
    return result.fold(
        v -> ResponseEntity.status(201).body(v.toString()),
        e -> ResponseEntity.status(409).body(e.code()));
  }
}
