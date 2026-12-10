package org.jobsite.content.api;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.content.api.dto.CacheEvictionRequest;
import org.jobsite.content.application.command.EvictContentCacheCommand;
import org.jobsite.content.domain.model.ContentErrors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * CMS webhook (package §12, Q-BC06-PL-08): the {@code X-Content-Webhook-Secret} header is compared
 * in constant time with {@code jobsite.content.cms.webhook-secret}; a blank configured secret
 * refuses every call (fail closed). 202 evicts the whole content cache.
 */
@RestController
@RequestMapping("/api/v1/")
public class CacheEvictionController {

  static final String SECRET_HEADER = "X-Content-Webhook-Secret";

  private final CommandBus commands;
  private final byte[] secret;

  public CacheEvictionController(
      CommandBus commands, @Value("${jobsite.content.cms.webhook-secret:}") String secret) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.secret = secret == null ? new byte[0] : secret.getBytes(StandardCharsets.UTF_8);
  }

  @PostMapping("/content-cache-evictions")
  @PublicEndpoint
  public ResponseEntity<Void> evict(
      @RequestHeader(name = SECRET_HEADER, required = false) String provided,
      @RequestBody(required = false) CacheEvictionRequest body) {
    if (!authorized(provided)) {
      throw new ResultFailureException(ContentErrors.webhookUnauthorized());
    }
    var result =
        commands.send(
            new EvictContentCacheCommand(
                body == null ? null : body.model(), body == null ? null : body.ref()));
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    return ResponseEntity.accepted().build();
  }

  boolean authorized(String provided) {
    if (secret.length == 0 || provided == null) {
      return false;
    }
    return MessageDigest.isEqual(secret, provided.getBytes(StandardCharsets.UTF_8));
  }
}
