package org.jobsite.content.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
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
 * CMS webhook (package §12, Q-BC06-PL-08). The {@code X-Content-Webhook-Secret} header is checked
 * first, in constant time ({@link MessageDigest#isEqual}), against {@code
 * jobsite.content.cms.webhook-secret} (stripped); a blank configured secret refuses every call
 * (fail closed) and a configured secret shorter than 16 bytes fails startup. Only an authorized
 * body is parsed (it is informational). 202 evicts the whole content cache.
 */
@RestController
@RequestMapping("/api/v1/")
public class CacheEvictionController {

  static final String SECRET_HEADER = "X-Content-Webhook-Secret";
  static final int MIN_SECRET_BYTES = 16;
  private static final int MAX_BODY_CHARS = 4096;

  private final CommandBus commands;
  private final ObjectMapper json;
  private final byte[] secret;

  public CacheEvictionController(
      CommandBus commands,
      ObjectMapper json,
      @Value("${jobsite.content.cms.webhook-secret:}") String secret) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.json = Objects.requireNonNull(json, "json");
    String configured = secret == null ? "" : secret.strip();
    this.secret = configured.getBytes(StandardCharsets.UTF_8);
    if (this.secret.length > 0 && this.secret.length < MIN_SECRET_BYTES) {
      throw new IllegalStateException(
          "jobsite.content.cms.webhook-secret must be at least 16 bytes (or blank to disable)");
    }
  }

  @PostMapping("/content-cache-evictions")
  @PublicEndpoint
  public ResponseEntity<Void> evict(
      @RequestHeader(name = SECRET_HEADER, required = false) String provided,
      @RequestBody(required = false) String body) {
    if (!authorized(provided)) {
      throw new ResultFailureException(ContentErrors.webhookUnauthorized());
    }
    JsonNode payload = parse(body);
    var result =
        commands.send(new EvictContentCacheCommand(text(payload, "model"), text(payload, "ref")));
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

  private JsonNode parse(String body) {
    if (body == null || body.isBlank()) {
      return json.createObjectNode();
    }
    if (body.length() > MAX_BODY_CHARS) {
      throw ContentResponses.invalid("webhook body too large");
    }
    try {
      return json.readTree(body);
    } catch (JsonProcessingException e) {
      throw ContentResponses.invalid("webhook body is not JSON");
    }
  }

  private static String text(JsonNode node, String field) {
    JsonNode v = node.path(field);
    return v.isValueNode() && !v.isNull() ? v.asText() : null;
  }
}
