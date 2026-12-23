package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.contracts.api.SystemSettingReader;
import org.jobsite.backoffice.contracts.api.SystemSettingView;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * System settings on the real stack: T-BC14-I04 (one transaction), the REST shape of US-55 and the
 * {@code SystemSettingReader} facade (package 9.1, A13 on PostgreSQL). Response DTOs mirror the
 * seam views: a setting has {@code settingKey, valueType, value, min, max, allowedValues,
 * descriptionAr, descriptionEn, updatedAt}; the detail has {@code setting} and {@code history}
 * (each change {@code oldValue, newValue, changedBy, reason, at}).
 */
class SystemSettingIT extends BackOfficeIntegrationTest {

  private static final String KEY = "identity-access.session-timeout-minutes";

  @Autowired private SystemSettingReader reader;

  private MockHttpServletResponse update(UUID admin, String key, String value, String reason)
      throws Exception {
    String reasonPart = reason == null ? "" : ",\"reason\":\"" + reason + "\"";
    return mvc.perform(
            put("/api/v1/admin/system-settings/" + key)
                .header(STUB_HEADER, admin(admin))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"value\":\"" + value + "\"" + reasonPart + "}"))
        .andReturn()
        .getResponse();
  }

  private long settingChangedEvents(String key) {
    return count(
        "SELECT count(*) FROM back_office.outbox WHERE event_type = 'SystemSettingChanged' AND payload::text LIKE ?",
        "%" + key + "%");
  }

  @Test
  @DisplayName(
      "T-BC14-I04 AC-BC14-14 AC-BC14-15 PUT the setting from 30 to 45 with a reason: the setting row, one system_setting_change row, one audit row (UPDATE_SYSTEM_SETTING, SYSTEM_SETTING, the key, before 30, after 45, the reason) and two outbox rows (#39 SystemSettingChanged and #38) are all committed")
  void updateWritesEverythingTogether() throws Exception {
    UUID admin = UUID.randomUUID();
    long eventsBefore = settingChangedEvents(KEY);

    MockHttpServletResponse response = update(admin, KEY, "45", "peak season");

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    assertThat(
            row(
                "SELECT value, updated_by FROM back_office.system_setting WHERE setting_key = ?",
                KEY))
        .containsEntry("value", "45")
        .containsEntry("updated_by", admin);
    assertThat(
            row(
                "SELECT old_value, new_value, changed_by, reason FROM back_office.system_setting_change WHERE setting_key = ?",
                KEY))
        .containsEntry("old_value", "30")
        .containsEntry("new_value", "45")
        .containsEntry("changed_by", admin)
        .containsEntry("reason", "peak season");
    var audit =
        row(
            "SELECT action, target_type, target_id, reason, before_value::text AS before_text, after_value::text AS after_text, outcome FROM back_office.admin_audit_entry WHERE admin_id = ?",
            admin);
    assertThat(audit)
        .containsEntry("action", "UPDATE_SYSTEM_SETTING")
        .containsEntry("target_type", "SYSTEM_SETTING")
        .containsEntry("target_id", KEY)
        .containsEntry("reason", "peak season")
        .containsEntry("outcome", "ACCEPTED");
    assertThat((String) audit.get("before_text")).contains("30");
    assertThat((String) audit.get("after_text")).contains("45");
    assertThat(settingChangedEvents(KEY) - eventsBefore).as("#39").isOne();
    String auditEntryId = body(response).path("auditEntryId").asText();
    assertThat(outboxCount("ModerationActionRecorded", auditEntryId)).as("#38").isOne();
  }

  @Test
  @DisplayName(
      "T-BC14-I04 INV-BC14-01 when the outbox insert of #38 fails inside the transaction nothing is kept: the setting keeps its value, no change row, no audit row and no #39 outbox row exist; the answer is a server-side error")
  void forcedFailureLeavesNothing() throws Exception {
    UUID admin = UUID.randomUUID();
    long eventsBefore = settingChangedEvents(KEY);
    Runnable undo = failOutboxInsert("ModerationActionRecorded", admin);
    MockHttpServletResponse response;
    try {
      response = update(admin, KEY, "45", "peak season");
    } finally {
      undo.run();
    }

    assertThat(response.getStatus()).isGreaterThanOrEqualTo(500);
    assertThat(row("SELECT value FROM back_office.system_setting WHERE setting_key = ?", KEY))
        .containsEntry("value", "30");
    assertThat(
            count(
                "SELECT count(*) FROM back_office.system_setting_change WHERE setting_key = ?",
                KEY))
        .isZero();
    assertThat(auditRowsOf(admin)).isZero();
    assertThat(settingChangedEvents(KEY)).isEqualTo(eventsBefore);
  }

  @Test
  @DisplayName(
      "T-BC14-A12 AC-BC14-14 the wire codes: a value of the wrong type is 400 BACK_OFFICE_SETTING_VALUE_INVALID, a value outside 5..240 is 400 BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION, an unknown key is 404 BACK_OFFICE_SETTING_NOT_FOUND; none of them leaves an audit row or a change")
  void rejectedUpdates() throws Exception {
    UUID admin = UUID.randomUUID();

    assertProblem(update(admin, KEY, "abc", null), 400, "BACK_OFFICE_SETTING_VALUE_INVALID");
    assertProblem(update(admin, KEY, "241", null), 400, "BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION");
    assertProblem(update(admin, KEY, "4", null), 400, "BACK_OFFICE_SETTING_CONSTRAINT_VIOLATION");
    assertProblem(
        update(admin, "identity-access.no-such-setting", "1", null),
        404,
        "BACK_OFFICE_SETTING_NOT_FOUND");

    assertThat(auditRowsOf(admin)).isZero();
    assertThat(count("SELECT count(*) FROM back_office.system_setting_change")).isZero();
    assertThat(row("SELECT value FROM back_office.system_setting WHERE setting_key = ?", KEY))
        .containsEntry("value", "30");
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 the range bounds 5 and 240 are accepted; a BOOLEAN given as \"TRUE\" is stored as \"true\"; the reason is optional")
  void boundsAndCanonicalBoolean() throws Exception {
    UUID admin = UUID.randomUUID();

    assertThat(update(admin, KEY, "5", null).getStatus()).isEqualTo(200);
    assertThat(update(admin, KEY, "240", null).getStatus()).isEqualTo(200);
    assertThat(update(admin, "identity-access.password-require-symbol", "TRUE", null).getStatus())
        .isEqualTo(200);

    assertThat(row("SELECT value FROM back_office.system_setting WHERE setting_key = ?", KEY))
        .containsEntry("value", "240");
    assertThat(
            row(
                "SELECT value FROM back_office.system_setting WHERE setting_key = ?",
                "identity-access.password-require-symbol"))
        .containsEntry("value", "true");
  }

  @Test
  @DisplayName(
      "T-BC14-A11 AC-BC14-14 GET /system-settings lists the 18 seeded settings; GET /system-settings/{key} returns the setting with its history after two changes, newest first; an unknown key is 404")
  void listAndDetail() throws Exception {
    UUID admin = UUID.randomUUID();
    update(admin, KEY, "45", "first");
    clock.advance(java.time.Duration.ofMinutes(1));
    update(admin, KEY, "60", "second");

    JsonNode list =
        body(
            mvc.perform(get("/api/v1/admin/system-settings").header(STUB_HEADER, admin(admin)))
                .andReturn()
                .getResponse());
    JsonNode detail =
        body(
            mvc.perform(
                    get("/api/v1/admin/system-settings/" + KEY).header(STUB_HEADER, admin(admin)))
                .andReturn()
                .getResponse());
    MockHttpServletResponse unknown =
        mvc.perform(
                get("/api/v1/admin/system-settings/identity-access.nope")
                    .header(STUB_HEADER, admin(admin)))
            .andReturn()
            .getResponse();

    assertThat(list).hasSize(18);
    assertThat(detail.path("setting").path("settingKey").asText()).isEqualTo(KEY);
    assertThat(detail.path("setting").path("value").asText()).isEqualTo("60");
    assertThat(detail.path("setting").path("valueType").asText()).isEqualTo("INTEGER");
    assertThat(detail.path("setting").path("descriptionAr").asText()).isNotBlank();
    assertThat(detail.path("setting").path("descriptionEn").asText()).isNotBlank();
    assertThat(detail.path("history")).hasSize(2);
    assertThat(detail.path("history").get(0).path("newValue").asText()).isEqualTo("60");
    assertThat(detail.path("history").get(0).path("oldValue").asText()).isEqualTo("45");
    assertThat(detail.path("history").get(1).path("newValue").asText()).isEqualTo("45");
    assertProblem(unknown, 404, "BACK_OFFICE_SETTING_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC14-A13 package 9.1 the SystemSettingReader facade answers the stored value and the constraints, an empty Optional for an unknown key, and the 17 identity-access keys by prefix; a change is visible at once")
  void readerFacade() throws Exception {
    UUID admin = UUID.randomUUID();
    assertThat(update(admin, KEY, "45", null).getStatus()).isEqualTo(200);

    Optional<SystemSettingView> view = reader.find(KEY);

    assertThat(view).isPresent();
    assertThat(view.get().settingKey()).isEqualTo(KEY);
    assertThat(view.get().value()).isEqualTo("45");
    assertThat(reader.find("identity-access.nope")).isEmpty();
    assertThat(reader.findByPrefix("identity-access.")).hasSize(17);
    assertThat(reader.findByPrefix("cv-job-analysis."))
        .extracting(SystemSettingView::settingKey)
        .containsExactly("cv-job-analysis.low-confidence-threshold");
    assertThat(reader.findByPrefix("notification.")).isEmpty();
  }
}
