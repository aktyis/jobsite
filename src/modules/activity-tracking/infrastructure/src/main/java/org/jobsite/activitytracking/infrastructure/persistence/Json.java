package org.jobsite.activitytracking.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.UncheckedIOException;
import java.util.Map;

/** The two JSON conversions of the jsonb columns (details, deleted_counts). */
final class Json {

  private static final TypeReference<Map<String, Long>> COUNTS = new TypeReference<>() {};

  private Json() {}

  static String write(ObjectMapper mapper, Map<String, ?> value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  static Map<String, Long> readCounts(ObjectMapper mapper, String text) {
    try {
      return mapper.readValue(text, COUNTS);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }
}
