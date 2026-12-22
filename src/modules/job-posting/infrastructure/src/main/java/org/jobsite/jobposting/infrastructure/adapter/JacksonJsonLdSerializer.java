package org.jobsite.jobposting.infrastructure.adapter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Objects;
import org.jobsite.jobposting.application.query.JsonLdSerializer;

/** JSON-LD document tree to text with the platform's Jackson mapper (Q-BC07-P11). */
public final class JacksonJsonLdSerializer implements JsonLdSerializer {

  private final ObjectMapper mapper;

  public JacksonJsonLdSerializer(ObjectMapper mapper) {
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  @Override
  public String serialize(Map<String, Object> document) {
    try {
      return mapper.writeValueAsString(document);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }
}
