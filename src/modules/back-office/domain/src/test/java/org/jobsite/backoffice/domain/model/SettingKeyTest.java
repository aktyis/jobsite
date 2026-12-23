package org.jobsite.backoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SettingKeyTest {

  @Test
  @DisplayName("T-BC14-U11 bad shape and unknown module are invalid, a known module is accepted")
  void keys() {
    assertThat(SettingKey.of("Bad Key").error().code())
        .isEqualTo(BackOfficeErrors.SETTING_KEY_INVALID);
    assertThat(SettingKey.of("unknown-module.x").error().code())
        .isEqualTo(BackOfficeErrors.SETTING_KEY_INVALID);
    assertThat(SettingKey.of(null).isFailure()).isTrue();
    assertThat(SettingKey.of("identity-access").isFailure()).isTrue();
    assertThat(SettingKey.of("identity-access.x" + "y".repeat(100)).isFailure()).isTrue();
    assertThat(SettingKey.of("identity-access.x").value().value()).isEqualTo("identity-access.x");
  }
}
