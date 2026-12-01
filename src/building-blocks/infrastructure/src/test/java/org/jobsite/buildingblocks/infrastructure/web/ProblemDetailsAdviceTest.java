package org.jobsite.buildingblocks.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.validation.FieldError;

/** Review S4: validation entries never carry Spring's conversion text (class names). */
class ProblemDetailsAdviceTest {

  @Test
  @DisplayName("a binding failure gets a fixed message and code typeMismatch")
  void bindingFailure() {
    FieldError mismatch =
        new FieldError(
            "req",
            "id",
            "x",
            true,
            new String[] {"typeMismatch.req.id", "typeMismatch"},
            null,
            "Failed to convert property value of type 'java.lang.String' to required type"
                + " 'java.util.UUID'");

    Map<String, String> entry = ProblemDetailsAdvice.entry("id", mismatch);

    assertThat(entry)
        .containsEntry("code", "typeMismatch")
        .containsEntry("message", "has an invalid value");
    assertThat(entry.toString()).doesNotContain("java.");
  }

  @Test
  @DisplayName("a Bean Validation error keeps its message and its last code")
  void constraintViolation() {
    FieldError blank =
        new FieldError(
            "req",
            "label",
            " ",
            false,
            new String[] {"NotBlank.req.label", "NotBlank"},
            null,
            "must not be blank");

    assertThat(ProblemDetailsAdvice.entry("label", blank))
        .containsEntry("code", "NotBlank")
        .containsEntry("message", "must not be blank");
  }
}
