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

  /**
   * Makes the text safe inside an HTML script element: the characters below only occur inside JSON
   * strings, where a unicode escape is equivalent.
   */
  static String escape(String json) {
    return json.replace("<", "\\u003c")
        .replace(">", "\\u003e")
        .replace("&", "\\u0026")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029");
  }

  @Override
  public String serialize(Map<String, Object> document) {
    try {
      return escape(mapper.writeValueAsString(document));
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }
}
