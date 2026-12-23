package org.jobsite.backoffice.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertEntry;
import static org.jobsite.backoffice.acceptance.support.AuditAssertions.assertSteps;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.backoffice.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.jobsite.backoffice.acceptance.support.BackOfficeHarness;
import org.jobsite.backoffice.acceptance.support.Codes;
import org.jobsite.backoffice.application.command.UpdateSystemSetting;
import org.jobsite.backoffice.application.query.FindSettingsByPrefix;
import org.jobsite.backoffice.application.query.FindSystemSetting;
import org.jobsite.backoffice.application.query.GetSystemSetting;
import org.jobsite.backoffice.application.query.ListSystemSettings;
import org.jobsite.backoffice.application.query.SettingDetailView;
import org.jobsite.backoffice.application.query.SettingView;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.SettingChange;
import org.jobsite.backoffice.domain.model.SettingValueType;
import org.jobsite.backoffice.domain.model.SystemSetting;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S2: system settings (US-55): T-BC14-A11, A12, A13. */
class SystemSettingsAcceptanceTest {

  private static final String TIMEOUT = "identity-access.session-timeout-minutes";
  private static final String SYMBOL = "identity-access.password-require-symbol";
  private static final String LOCKOUT = "identity-access.lockout-max-failed-attempts";
  private static final String CV = "cv-job-analysis.low-confidence-threshold";

  private BackOfficeHarness h;

  @BeforeEach
  void setUp() {
    h = new BackOfficeHarness();
    h.setting(TIMEOUT, SettingValueType.INTEGER, "30", "5", "240");
    h.setting(SYMBOL, SettingValueType.BOOLEAN, "false", null, null);
    h.setting(LOCKOUT, SettingValueType.INTEGER, "5", "3", "20");
    h.setting(CV, SettingValueType.INTEGER, "70", "0", "100");
  }

  private Result<CompositeAdminActionResult> update(String key, String value, String reason) {
    return h.bus.send(new UpdateSystemSetting(h.key(key), value, reason, h.admin));
  }

  private SystemSetting stored(String key) {
    return h.settings.findByKey(h.key(key)).orElseThrow();
  }

  // ------------------------------------------------------------------ A11

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 AC-BC14-15 AC-BC14-16 UpdateSystemSetting(session timeout 30 -> 45): stored 45; history old 30 / new 45 with admin, reason and time; one audit entry with before \"30\" and after \"45\"; the outbox order is #39 SystemSettingChanged(key, \"45\", admin) and then #38")
  void updateStoresHistoryAuditAndEvents() {
    CompositeAdminActionResult result = assertSuccess(update(TIMEOUT, "45", "exam season"));

    SystemSetting setting = stored(TIMEOUT);
    assertThat(setting.value()).isEqualTo("45");
    assertThat(setting.history()).hasSize(1);
    SettingChange change = setting.history().get(0);
    assertThat(change.oldValue()).isEqualTo("30");
    assertThat(change.newValue()).isEqualTo("45");
    assertThat(change.changedBy()).isEqualTo(BackOfficeHarness.adminOf(h.admin));
    assertThat(change.reason()).isEqualTo("exam season");
    assertThat(change.at()).isEqualTo(h.clock.instant());
    assertThat(setting.updatedAt()).isEqualTo(h.clock.instant());

    AdminAuditEntry entry = h.audit.only();
    assertEntry(
        h,
        entry,
        h.admin,
        AdminAction.UPDATE_SYSTEM_SETTING,
        AuditTargetType.SYSTEM_SETTING,
        TIMEOUT,
        ActionOutcome.ACCEPTED);
    assertThat(entry.before()).isEqualTo("30");
    assertThat(entry.after()).isEqualTo("45");
    assertThat(entry.reason()).isEqualTo("exam season");
    assertSteps(result, entry);

    List<IntegrationEvent> published = h.events.events();
    assertThat(published).hasSize(2);
    assertThat(published.get(0)).isInstanceOf(SystemSettingChanged.class);
    SystemSettingChanged changed = (SystemSettingChanged) published.get(0);
    assertThat(changed.settingKey()).isEqualTo(TIMEOUT);
    assertThat(changed.newValue()).isEqualTo("45");
    assertThat(changed.changedBy()).isEqualTo(BackOfficeHarness.adminOf(h.admin));
    assertThat(published.get(1)).isInstanceOf(ModerationActionRecorded.class);
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-16 a change without a reason is allowed (reason is optional): the audit entry has no reason and the history keeps none")
  void reasonIsOptional() {
    assertSuccess(update(TIMEOUT, "45", null));

    assertThat(h.audit.only().reason()).isNull();
    assertThat(stored(TIMEOUT).history().get(0).reason()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 U03 U06 the value is stored in canonical form: BOOLEAN \"TRUE\" becomes \"true\", an INTEGER with the range bounds 5 and 240 is accepted")
  void canonicalValuesAndInclusiveBounds() {
    assertSuccess(update(SYMBOL, "TRUE", null));
    assertThat(stored(SYMBOL).value()).isEqualTo("true");
    assertThat(h.audit.byTarget(SYMBOL).get(0).after()).isEqualTo("true");

    assertSuccess(update(TIMEOUT, "5", null));
    assertThat(stored(TIMEOUT).value()).isEqualTo("5");
    assertSuccess(update(TIMEOUT, "240", null));
    assertThat(stored(TIMEOUT).value()).isEqualTo("240");
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 U05 the same value is a Success that changes nothing: no history entry and no #39")
  void sameValueChangesNothing() {
    assertSuccess(update(TIMEOUT, "30", "same"));

    assertThat(stored(TIMEOUT).value()).isEqualTo("30");
    assertThat(stored(TIMEOUT).history()).isEmpty();
    assertThat(h.published(SystemSettingChanged.class)).isEmpty();
  }

  // ------------------------------------------------------------------ A12

  @Test
  @DisplayName(
      "T-BC14-A12 AC-BC14-14 U04 a value beyond the range is BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION (VALIDATION): 1000, 241 and 4 are rejected; nothing is stored, audited or published")
  void constraintViolationLeavesNoTrace() {
    for (String bad : List.of("1000", "241", "4")) {
      assertFailure(
          update(TIMEOUT, bad, "no"), Codes.SETTING_CONSTRAINT_VIOLATION, ErrorKind.VALIDATION);
    }

    assertThat(stored(TIMEOUT).value()).isEqualTo("30");
    assertThat(stored(TIMEOUT).history()).isEmpty();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A12 AC-BC14-14 U04 U06 a value of the wrong type is BACK_OFFICE_SETTING_VALUE_INVALID (VALIDATION): \"abc\" for an INTEGER, \"yes\" for a BOOLEAN; no audit and no event")
  void wrongTypeLeavesNoTrace() {
    assertFailure(update(TIMEOUT, "abc", null), Codes.SETTING_VALUE_INVALID, ErrorKind.VALIDATION);
    assertFailure(update(SYMBOL, "yes", null), Codes.SETTING_VALUE_INVALID, ErrorKind.VALIDATION);

    assertThat(stored(SYMBOL).value()).isEqualTo("false");
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A12 AC-BC14-14 an unknown setting key is BACK_OFFICE_SETTING_NOT_FOUND (NOT_FOUND); no audit and no event")
  void unknownSetting() {
    assertFailure(
        h.bus.send(
            new UpdateSystemSetting(h.key("identity-access.no-such-setting"), "1", null, h.admin)),
        Codes.SETTING_NOT_FOUND,
        ErrorKind.NOT_FOUND);

    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  // ------------------------------------------------------------------ queries

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 ListSystemSettings lists every setting with its type, value and constraints; reading publishes and audits nothing")
  void listSettings() {
    List<SettingView> views = assertSuccess(h.bus.ask(new ListSystemSettings(h.admin)));

    assertThat(views)
        .extracting(SettingView::settingKey)
        .containsExactlyInAnyOrder(TIMEOUT, SYMBOL, LOCKOUT, CV);
    SettingView timeout =
        views.stream().filter(v -> v.settingKey().equals(TIMEOUT)).findFirst().orElseThrow();
    assertThat(timeout.valueType()).isEqualTo("INTEGER");
    assertThat(timeout.value()).isEqualTo("30");
    assertThat(timeout.min()).isEqualByComparingTo("5");
    assertThat(timeout.max()).isEqualByComparingTo("240");
    assertThat(timeout.descriptionAr()).isNotBlank();
    assertThat(timeout.descriptionEn()).isNotBlank();
    assertThat(h.audit.size()).isZero();
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-16 GetSystemSetting returns the setting with its history after a change; an unknown key is BACK_OFFICE_SETTING_NOT_FOUND")
  void getSettingWithHistory() {
    assertSuccess(update(TIMEOUT, "45", "first"));
    h.clock.advance(Duration.ofMinutes(1));
    assertSuccess(update(TIMEOUT, "60", "second"));

    SettingDetailView detail =
        assertSuccess(h.bus.ask(new GetSystemSetting(h.key(TIMEOUT), h.admin)));

    assertThat(detail.setting().value()).isEqualTo("60");
    assertThat(detail.history()).hasSize(2);
    assertThat(detail.history())
        .extracting(SettingChange::newValue)
        .containsExactlyInAnyOrder("45", "60");
    assertThat(detail.history())
        .extracting(SettingChange::oldValue)
        .containsExactlyInAnyOrder("30", "45");
    assertFailure(
        h.bus.ask(new GetSystemSetting(h.key("identity-access.no-such-setting"), h.admin)),
        Codes.SETTING_NOT_FOUND,
        ErrorKind.NOT_FOUND);
  }

  // ------------------------------------------------------------------ A13

  @Test
  @DisplayName(
      "T-BC14-A13 AC-BC14-15 after A11 the SystemSettingReader query FindSystemSetting answers \"45\" at once, with its type and the update time")
  void readerSeesTheChangeAtOnce() {
    assertSuccess(update(TIMEOUT, "45", "exam season"));

    Optional<SystemSettingView> found = assertSuccess(h.bus.ask(new FindSystemSetting(TIMEOUT)));

    assertThat(found).isPresent();
    assertThat(found.get().settingKey()).isEqualTo(TIMEOUT);
    assertThat(found.get().value()).isEqualTo("45");
    assertThat(found.get().valueType()).isEqualTo("INTEGER");
    assertThat(found.get().updatedAt()).isEqualTo(h.clock.instant());
    assertThat(assertSuccess(h.bus.ask(new FindSystemSetting("identity-access.no-such-setting"))))
        .isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-A13 AC-BC14-15 FindSettingsByPrefix(\"identity-access.\") answers the identity-access settings only; no actor is needed (other modules read it)")
  void readerByPrefix() {
    List<SystemSettingView> views =
        assertSuccess(h.bus.ask(new FindSettingsByPrefix("identity-access.")));

    assertThat(views)
        .extracting(SystemSettingView::settingKey)
        .containsExactlyInAnyOrder(TIMEOUT, SYMBOL, LOCKOUT);
  }
}
