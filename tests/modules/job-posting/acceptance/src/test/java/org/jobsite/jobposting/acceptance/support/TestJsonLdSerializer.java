package org.jobsite.jobposting.acceptance.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.UncheckedIOException;
import java.util.Map;
import org.jobsite.jobposting.application.query.JsonLdSerializer;

/**
 * The application port {@link JsonLdSerializer} (Q-BC07-P11) for level A: plain Jackson, so the
 * test parses exactly the document tree the application built.
 */
public final class TestJsonLdSerializer implements JsonLdSerializer {

  private final ObjectMapper mapper =
      new ObjectMapper()
          .registerModule(new JavaTimeModule())
          .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

  @Override
  public String serialize(Map<String, Object> document) {
    try {
      return mapper.writeValueAsString(document);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }
}
