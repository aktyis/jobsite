package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jobsite.system.support.SystemTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * S6 — #36 {@code TaxonomyUpdated} from the real BC-02 to the real BC-04 (Saga_Catalog §10
 * "Taxonomy release": BC-04 flags references to retired items). An ADMIN adds a skill and publishes
 * a release, a seeker puts it on the profile, the ADMIN retires it and publishes again; the release
 * event reaches BC-04's inbox through the real relay, BC-04 writes a retired-skill task and its
 * worker flags the seeker's skill.
 */
class TaxonomyRetirementPropagationSystemTest extends SystemTest {

  private static final String CHANGE_SET = "/api/v1/taxonomy-change-sets/current";
  private static final String HANDLER = "job-seeker-profile.TaxonomyUpdatedHandler";

  @Test
  @DisplayName(
      "T-SYS-50 #36 TaxonomyUpdated: a skill added in release N is accepted on a seeker profile; retiring it in release N+1 reaches BC-04 through the real relay+inbox (handler job-seeker-profile.TaxonomyUpdatedHandler, correlationId of the publish request) and the seeker's skill is flagged retired (GET /me skills[].retired = true); a seeker without the skill is untouched")
  void retiredSkillIsFlagged() throws Exception {
    String admin = adminHeader();
    String code = "SYS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);

    // Given a new skill in a published release
    ResponseEntity<String> proposed =
        postJson(
            CHANGE_SET + "/skills",
            Map.of(
                "code",
                code,
                "labelAr",
                "مهارة " + code,
                "labelEn",
                "Skill " + code,
                "skillType",
                "HARD",
                "synonyms",
                List.of()),
            admin);
    assertThat(proposed.getStatusCode().value()).as(proposed.getBody()).isEqualTo(201);
    UUID added = publishRelease(admin);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("job_seeker_profile", added, HANDLER)));

    // And a seeker holding it, and a seeker without it
    Login holder = givenActiveSeeker();
    Login other = givenActiveSeeker();
    ResponseEntity<String> skills =
        putJson(
            "/api/v1/job-seekers/me/sections/SKILLS",
            Map.of(
                "entries",
                List.of(Map.of("skillCode", code, "importance", "PRIMARY", "skillType", "HARD"))),
            seekerHeader(holder));
    assertThat(skills.getStatusCode().value()).as(skills.getBody()).isEqualTo(200);
    assertThat(skill(holder, code).path("retired").asBoolean()).isFalse();

    // When the ADMIN retires the skill and publishes the next release
    ResponseEntity<String> retire =
        postJson(CHANGE_SET + "/retirements", Map.of("itemType", "SKILL", "code", code), admin);
    assertThat(retire.getStatusCode().value()).as(retire.getBody()).isEqualTo(201);
    UUID retired = publishRelease(admin);

    // Then BC-04 processes #36 and its worker flags the holder's skill
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("job_seeker_profile", retired, HANDLER)));
    assertThat(
            jdbc.sql(
                    "SELECT payload::text FROM job_seeker_profile.inbox"
                        + " WHERE event_id = :e AND handler_name = :h")
                .param("e", retired)
                .param("h", HANDLER)
                .query(String.class)
                .single())
        .contains(code, "RETIRED");
    await(Duration.ofSeconds(20))
        .until(() ->
            count(
                    "SELECT count(*) FROM job_seeker_profile.skill_entry"
                        + " WHERE job_seeker_id = ? AND skill_code = ? AND retired_flag",
                    holder.id().value(),
                    code)
                == 1);
    assertThat(skill(holder, code).path("retired").asBoolean()).isTrue();
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.skill_entry WHERE job_seeker_id = ?",
                other.id().value()))
        .isZero();
    await(Duration.ofSeconds(20))
        .until(() ->
            count(
                    "SELECT count(*) FROM job_seeker_profile.retired_skill_task"
                        + " WHERE job_seeker_id = ?",
                    holder.id().value())
                == 0);
  }

  /** Publishes the current change set; returns the #36 event id (found by the correlationId). */
  private UUID publishRelease(String admin) {
    UUID correlation = UUID.randomUUID();
    ResponseEntity<String> published =
        sendJson(HttpMethod.POST, "/api/v1/taxonomy-releases", null, admin, correlation);
    assertThat(published.getStatusCode().value()).as(published.getBody()).isEqualTo(201);
    List<UUID> events =
        jdbc.sql(
                "SELECT event_id FROM taxonomy.outbox"
                    + " WHERE event_type = 'TaxonomyUpdated' AND correlation_id = :c")
            .param("c", correlation)
            .query(UUID.class)
            .list();
    assertThat(events).as("one #36 per release, with the request's correlationId").hasSize(1);
    return events.get(0);
  }

  private JsonNode skill(Login seeker, String code) throws Exception {
    ResponseEntity<String> me = get("/api/v1/job-seekers/me", seekerHeader(seeker));
    assertThat(me.getStatusCode().value()).as(me.getBody()).isEqualTo(200);
    for (JsonNode s : body(me).path("skills")) {
      if (code.equals(s.path("skillCode").asText()) || code.equals(s.path("code").asText())) {
        return s;
      }
    }
    throw new AssertionError("skill " + code + " not on the profile: " + me.getBody());
  }
}
