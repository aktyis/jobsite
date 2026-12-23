package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.jobsite.system.support.SystemTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * S3 — #39 {@code SystemSettingChanged} for an {@code identity-access.*} key, published by the real
 * BC-14 settings API, reaches IAM through the real relay and inbox and changes its behaviour: the
 * lockout threshold (AC-BC01-40, Event Map #39 consumers).
 */
class SystemSettingPropagationSystemTest extends SystemTest {

  private static final String KEY = "identity-access.lockout-max-failed-attempts";
  private static final String HANDLER = "identity-access.SystemSettingChangedSubscriber";
  private static final String LOCKED = "IDENTITY_ACCESS_ACCOUNT_LOCKED";

  @Test
  @DisplayName(
      "T-SYS-20 AC-BC01-40 #39 lockout-max-failed-attempts=3 from the real BC-14 settings API reaches IAM via the real relay+inbox: before, 3 wrong passwords do not lock; after, 3 wrong passwords lock (423 IDENTITY_ACCESS_ACCOUNT_LOCKED)")
  void lockoutThresholdFollowsSetting() throws Exception {
    Login before = givenActiveSeeker();
    Login after = givenActiveSeeker();

    // Given the default threshold (5): three wrong passwords, then the right one still logs in
    failThreeTimes(before);
    ResponseEntity<String> stillOpen = logIn(before.email(), PASSWORD);
    assertThat(stillOpen.getStatusCode().value()).as(stillOpen.getBody()).isEqualTo(201);

    try {
      // When an admin changes the setting through BC-14 (#39 with the new threshold)
      UUID eventId = changeSetting("3");
      assertThat(
              jdbc.sql(
                      "SELECT setting_value FROM identity_access.security_setting"
                          + " WHERE setting_key = :k AND source_event_id = :e")
                  .param("k", KEY)
                  .param("e", eventId)
                  .query(String.class)
                  .single())
          .isEqualTo("3");

      // Then three wrong passwords lock the account; the right password is refused
      failThreeTimes(after);
      ResponseEntity<String> locked = logIn(after.email(), PASSWORD);
      assertThat(locked.getStatusCode().value()).as(locked.getBody()).isEqualTo(423);
      assertThat(body(locked).path("code").asText()).isEqualTo(LOCKED);
    } finally {
      changeSetting("5");
    }
  }

  private void failThreeTimes(Login login) {
    for (int i = 0; i < 3; i++) {
      ResponseEntity<String> r = logIn(login.email(), "Wrong-" + i + "x9");
      assertThat(r.getStatusCode().value()).as("attempt %d: %s", i + 1, r.getBody()).isIn(401, 423);
    }
  }

  /**
   * Changes the setting through the real BC-14 API (ADMIN with MFA) and waits until IAM processed
   * the resulting #39; returns its eventId.
   */
  private UUID changeSetting(String value) {
    UUID correlation = UUID.randomUUID();
    ResponseEntity<String> put =
        sendJson(
            HttpMethod.PUT,
            "/api/v1/admin/system-settings/" + KEY,
            Map.of("value", value, "reason", "system test"),
            adminHeader(),
            correlation);
    assertThat(put.getStatusCode().value()).as(put.getBody()).isEqualTo(200);
    UUID eventId =
        jdbc.sql(
                "SELECT event_id FROM back_office.outbox WHERE correlation_id = :c"
                    + " AND event_type = 'SystemSettingChanged'")
            .param("c", correlation)
            .query(UUID.class)
            .single();
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("identity_access", eventId, HANDLER)));
    return eventId;
  }
}
