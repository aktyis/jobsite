package org.jobsite.identityaccess.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-01")
class LoggingMessageSenderTest {

  @Test
  @DisplayName("arch S-1: the stub log shows only the email domain and the last 3 mobile digits")
  void masks() {
    assertThat(LoggingMessageSender.mask("lina@example.ps")).isEqualTo("***@example.ps");
    assertThat(LoggingMessageSender.mask("+970599000111")).isEqualTo("***111");
    assertThat(LoggingMessageSender.mask("12")).isEqualTo("***");
    assertThat(LoggingMessageSender.mask(null)).isEqualTo("***");
  }
}
