package org.jobsite.backoffice.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SystemSettingTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final LocalizedText TEXT = new LocalizedText("ar", "en");
  private final AdminId admin = new AdminId(UUID.randomUUID());

  private static SystemSetting integer() {
    return SystemSetting.define(
        SettingKey.of("identity-access.session-timeout-minutes").value(),
        SettingValueType.INTEGER,
        "70",
        new SettingConstraints(BigDecimal.ZERO, new BigDecimal("100"), null),
        TEXT,
        NOW);
  }

  private static SystemSetting setting(
      String key, SettingValueType type, String value, SettingConstraints constraints) {
    return SystemSetting.define(SettingKey.of(key).value(), type, value, constraints, TEXT, NOW);
  }

  @Test
  @DisplayName("T-BC14-U03 a valid change stores the value, one history row and raises the event")
  void validChange() {
    SystemSetting s = integer();

    Result<Boolean> r = s.change("85", admin, "tune", NOW.plusSeconds(5));

    assertThat(r.isFailure()).isFalse();
    assertThat(r.value()).isTrue();
    assertThat(s.value()).isEqualTo("85");
    assertThat(s.updatedBy()).isEqualTo(admin);
    assertThat(s.updatedAt()).isEqualTo(NOW.plusSeconds(5));
    assertThat(s.pendingChanges()).hasSize(1);
    SettingChange change = s.pendingChanges().get(0);
    assertThat(change.oldValue()).isEqualTo("70");
    assertThat(change.newValue()).isEqualTo("85");
    assertThat(change.changedBy()).isEqualTo(admin);
    assertThat(change.reason()).isEqualTo("tune");
    assertThat(s.history()).hasSize(1);
    assertThat(s.domainEvents()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC14-U03 bounds are inclusive")
  void inclusiveBounds() {
    assertThat(integer().change("0", admin, null, NOW).isFailure()).isFalse();
    assertThat(integer().change("100", admin, null, NOW).isFailure()).isFalse();
  }

  @Test
  @DisplayName("T-BC14-U04 out of range and not a number are rejected without history")
  void invalidChanges() {
    SystemSetting s = integer();

    Result<Boolean> high = s.change("101", admin, null, NOW);
    Result<Boolean> low = s.change("-1", admin, null, NOW);
    Result<Boolean> text = s.change("abc", admin, null, NOW);

    assertThat(high.error().code()).isEqualTo(BackOfficeErrors.SETTING_CONSTRAINT_VIOLATION);
    assertThat(low.error().code()).isEqualTo(BackOfficeErrors.SETTING_CONSTRAINT_VIOLATION);
    assertThat(text.error().code()).isEqualTo(BackOfficeErrors.SETTING_VALUE_INVALID);
    assertThat(s.value()).isEqualTo("70");
    assertThat(s.history()).isEmpty();
    assertThat(s.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC14-U05 the same value is a success that changes nothing")
  void sameValue() {
    SystemSetting s = integer();

    Result<Boolean> r = s.change("70", admin, null, NOW);

    assertThat(r.isFailure()).isFalse();
    assertThat(r.value()).isFalse();
    assertThat(s.history()).isEmpty();
    assertThat(s.domainEvents()).isEmpty();
  }

  @Test
  @DisplayName("T-BC14-U06 BOOLEAN canonical form, DURATION and allowed-values STRING")
  void otherTypes() {
    SystemSetting bool =
        setting(
            "identity-access.password-require-symbol",
            SettingValueType.BOOLEAN,
            "false",
            SettingConstraints.none());
    assertThat(bool.change("TRUE", admin, null, NOW).value()).isTrue();
    assertThat(bool.value()).isEqualTo("true");
    assertThat(bool.change("yes", admin, null, NOW).error().code())
        .isEqualTo(BackOfficeErrors.SETTING_VALUE_INVALID);

    SystemSetting duration =
        setting(
            "identity-access.lockout-duration",
            SettingValueType.DURATION,
            "PT15M",
            SettingConstraints.none());
    assertThat(duration.change("PT30M", admin, null, NOW).value()).isTrue();
    assertThat(duration.value()).isEqualTo("PT30M");
    assertThat(duration.change("30 minutes", admin, null, NOW).error().code())
        .isEqualTo(BackOfficeErrors.SETTING_VALUE_INVALID);

    SystemSetting text =
        setting(
            "identity-access.mode",
            SettingValueType.STRING,
            "A",
            new SettingConstraints(null, null, Set.of("A", "B")));
    assertThat(text.change("B", admin, null, NOW).value()).isTrue();
    assertThat(text.change("C", admin, null, NOW).error().code())
        .isEqualTo(BackOfficeErrors.SETTING_CONSTRAINT_VIOLATION);
  }
}
