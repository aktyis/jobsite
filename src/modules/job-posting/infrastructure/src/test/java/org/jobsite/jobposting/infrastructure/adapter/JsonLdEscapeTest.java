package org.jobsite.jobposting.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-07")
class JsonLdEscapeTest {

  @Test
  void aScriptEndTagInATitleCannotBreakOutOfTheScriptElement() {
    String json =
        new JacksonJsonLdSerializer(new ObjectMapper())
            .serialize(Map.of("title", "</script><script>alert(1)&\u2028"));
    assertThat(json)
        .doesNotContain("<")
        .doesNotContain(">")
        .doesNotContain("&")
        .doesNotContain("\u2028");
    assertThat(json).contains("\\u003c/script\\u003e");
  }
}
