package org.jobsite.buildingblocks.infrastructure.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.util.Objects;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.infrastructure.json.KernelJacksonModule;

/**
 * Event payloads as {@code jsonb} (Foundations §5.8, §6.5): typed IDs and single-value identifiers
 * as plain strings, {@code Instant} as ISO-8601, unknown properties ignored (tolerant reader).
 * Independent of the REST {@code ObjectMapper}, so web settings never change the event format.
 */
public final class JacksonEventSerializer {

  private final ObjectMapper mapper =
      JsonMapper.builder()
          .addModule(new JavaTimeModule())
          .addModule(new KernelJacksonModule())
          .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
          .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
          .build();

  /** The payload as JSON. */
  public String serialize(IntegrationEvent payload) {
    Objects.requireNonNull(payload, "payload");
    try {
      return mapper.writeValueAsString(payload);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot serialize " + payload.getClass().getName(), e);
    }
  }

  /** The payload read from JSON. */
  public <E extends IntegrationEvent> E deserialize(String json, Class<E> type) {
    Objects.requireNonNull(json, "json");
    Objects.requireNonNull(type, "type");
    try {
      return mapper.readValue(json, type);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot deserialize " + type.getName(), e);
    }
  }
}
