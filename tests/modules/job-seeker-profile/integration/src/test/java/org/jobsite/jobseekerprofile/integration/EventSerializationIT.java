package org.jobsite.jobseekerprofile.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.infrastructure.messaging.JacksonEventSerializer;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.BehaviorConsentChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.jobseekerprofile.contracts.events.LocationPayload;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.jobsite.jobseekerprofile.contracts.events.SalaryRangePayload;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.jobseekerprofile.integration.support.JobSeekerProfileIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — the wire format of every §8.1 record and {@code SeekerDataPurged} with the kernel
 * serializer, and of the #1 row the registration really writes into the outbox (T-BC04-I11;
 * AC-BC04-05, -47, -51).
 */
class EventSerializationIT extends JobSeekerProfileIntegrationTest {

  private static final JobSeekerId ID =
      new JobSeekerId(UUID.fromString("00000000-0000-4000-a000-0000000000a1"));
  private static final Instant AT = Instant.parse("2026-12-08T09:00:00Z");

  private final JacksonEventSerializer serializer = new JacksonEventSerializer();
  private final ObjectMapper mapper = new ObjectMapper();

  private static List<IntegrationEvent> samples() {
    UUID resume = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
    return List.of(
        new JobSeekerRegistered(ID, Language.AR, AT),
        new OnboardingLevelCompleted(ID, 2),
        new ResumeUploaded(
            ID,
            resume,
            new DocumentId(UUID.fromString("00000000-0000-4000-a000-0000000000d1")),
            "PDF"),
        new ProfileUpdated(ID, List.of("SKILLS")),
        new ParsedInformationCorrected(
            ID, resume, List.of(UUID.fromString("00000000-0000-4000-a000-0000000000f1"))),
        new JobPreferencesChanged(
            ID,
            new PreferencesPayload(
                List.of("FULL_TIME"),
                List.of("IT"),
                List.of(new LocationPayload("RAMALLAH", null)),
                new SalaryRangePayload(new BigDecimal("3000"), new BigDecimal("6000"), "ILS"),
                List.of("HYBRID"))),
        new ProfileVisibilityChanged(ID, "PRIVATE"),
        new AccountDeletionRequested(ID, AT),
        new JobSeekerDeactivated(ID, "break", false),
        new BehaviorConsentChanged(ID, true, AT),
        new JobSeekerReactivated(ID, true, AT),
        new AccountDeletionCompleted(ID, AT, AT.plusSeconds(3600)),
        new SeekerDataPurged(ID, PurgeContext.DLS, AT));
  }

  @Test
  @DisplayName(
      "T-BC04-I11 AC-BC04-51 every §8.1 record and SeekerDataPurged serialises jobSeekerId as a plain UUID string, round-trips equal, aggregateType JobSeeker, aggregateId() = jobSeekerId")
  void wireFormat() throws Exception {
    for (IntegrationEvent event : samples()) {
      String json = serializer.serialize(event);
      JsonNode node = mapper.readTree(json);

      assertThat(node.path("jobSeekerId").isTextual())
          .as("%s jobSeekerId in %s", event, json)
          .isTrue();
      assertThat(node.path("jobSeekerId").asText()).isEqualTo(ID.value().toString());
      assertThat(serializer.deserialize(json, event.getClass())).isEqualTo(event);
      assertThat(event.aggregateId()).isEqualTo(ID.value().toString());
      assertThat(event.getClass().getAnnotation(IntegrationEventType.class).aggregateType())
          .isEqualTo("JobSeeker");
    }
    JsonNode purged =
        mapper.readTree(serializer.serialize(new SeekerDataPurged(ID, PurgeContext.DLS, AT)));
    assertThat(purged.path("context").asText()).isEqualTo("DLS");
  }

  @Test
  @DisplayName(
      "T-BC04-I11 AC-BC04-04 AC-BC04-05 AC-BC04-51 the registration's outbox row #1 JobSeekerRegistered v1: aggregate JobSeeker/<id>, payload {jobSeekerId, preferredLanguage, registeredAt} without name, email, mobile or gender")
  void registrationOutboxRow() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    JobSeekerId id = givenRegistered(email, mobile);

    List<Map<String, Object>> rows = outbox(id, "JobSeekerRegistered");

    assertThat(rows).hasSize(1);
    Map<String, Object> row = rows.get(0);
    assertThat(row.get("event_version")).isEqualTo(1);
    assertThat(row.get("aggregate_type")).isEqualTo("JobSeeker");
    String payload = (String) row.get("payload");
    JsonNode node = mapper.readTree(payload);
    assertThat(node.path("jobSeekerId").asText()).isEqualTo(id.value().toString());
    assertThat(payload)
        .doesNotContain(email)
        .doesNotContain(mobile)
        .doesNotContain("Lina")
        .doesNotContain("Haddad")
        .doesNotContain("FEMALE");
  }
}
