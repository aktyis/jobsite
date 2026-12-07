package org.jobsite.documentlanguage.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S5(c): If-None-Match matching. */
@Tag("BC-03")
class PublicDocumentControllerTest {

  private static final String SHA = "ab".repeat(32);

  @Test
  @DisplayName("strong, weak, listed and * tags match; others and absent do not")
  void matches() {
    assertThat(PublicDocumentController.matches(null, SHA)).isFalse();
    assertThat(PublicDocumentController.matches("\"" + SHA + "\"", SHA)).isTrue();
    assertThat(PublicDocumentController.matches("W/\"" + SHA + "\"", SHA)).isTrue();
    assertThat(PublicDocumentController.matches("\"other\", \"" + SHA + "\"", SHA)).isTrue();
    assertThat(PublicDocumentController.matches("*", SHA)).isTrue();
    assertThat(PublicDocumentController.matches("\"other\"", SHA)).isFalse();
    assertThat(PublicDocumentController.matches("", SHA)).isFalse();
  }
}
