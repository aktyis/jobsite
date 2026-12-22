package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.system.support.SystemTest;
import org.jobsite.system.support.UpstreamStandIns;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;

/**
 * Wave 3 — BC-08 partner-integration to BC-07 job-posting: registration, MoL recommendation and
 * approval (#34 to the BC-14 stand-in), mapping, CSV import by the host's import worker, BC-07's
 * compliance check (BC-08's {@code JobSchemaCompliancePort}), #35 through the real relay and inbox,
 * and the PARTNER posting BC-07 creates or updates.
 */
class PartnerImportSystemTest extends SystemTest {

  private static final String BASE = "/api/v1/partners";
  private static final String IMPORT_HANDLER = "job-posting.JobImportedFromPartnerSubscriber";
  private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final String HEADER = "job_id,title,details,posted,deadline,type,city,link";

  private static final String MAPPINGS =
      """
      {"mappings":[
       {"partnerField":"job_id","standardField":"IDENTIFIER"},
       {"partnerField":"title","standardField":"TITLE"},
       {"partnerField":"details","standardField":"DESCRIPTION"},
       {"partnerField":"posted","standardField":"DATE_POSTED",
        "transform":{"type":"DATE_FORMAT","pattern":"dd/MM/yyyy"}},
       {"partnerField":"deadline","standardField":"VALID_THROUGH",
        "transform":{"type":"DATE_FORMAT","pattern":"dd/MM/yyyy"}},
       {"partnerField":"type","standardField":"EMPLOYMENT_TYPE",
        "transform":{"type":"ENUM_LOOKUP","table":{"Full time":"FULL_TIME"}}},
       {"partnerField":"city","standardField":"JOB_LOCATION_GOVERNORATE"},
       {"partnerField":"link","standardField":"URL"}]}
      """;

  @Autowired PartnerAdministrationApi partnerAdmin;

  @Test
  @DisplayName(
      "T-SYS-70 BC-08->BC-07 #34/#35 a partner registers (PARTNER role), is MoL-recommended and approved by BC-14's API (#34 PartnerOnboarded reaches the BC-14 stand-in inbox), activates its mapping and uploads a CSV: the worker accepts the compliant row and records the non-compliant one as a row error; #35 through the real relay+inbox makes BC-07 create one PARTNER posting (source attribution, backlink, #22 without employer); a second file with a changed title updates the same posting, a row error never reaches BC-07")
  void partnerImportCreatesPostings() throws Exception {
    UUID contact = UUID.randomUUID();
    String partnerStub = contact + ";roles=PARTNER;mfa=false";
    String tag = UUID.randomUUID().toString().substring(0, 8);

    // Registered over REST; an unapproved partner cannot import yet
    ResponseEntity<String> registered =
        postJson(
            BASE,
            Map.of(
                "organizationName", "Sample Jobs " + tag,
                "website", "https://sample-" + tag + ".example.ps",
                "contactName", "Rami Khalil",
                "contactEmail", "rami-" + tag + "@sample.example.ps",
                "contactPhone", "+970599123456"),
            partnerStub);
    assertThat(registered.getStatusCode().value()).as(registered.getBody()).isEqualTo(201);
    UUID partnerId = UUID.fromString(body(registered).path("partnerId").asText());
    assertThat(
            upload(partnerId, partnerStub, csv(row("X-" + tag, "Early", "PS-HBN", 30)))
                .getStatusCode()
                .value())
        .isEqualTo(409);

    // MoL flag and approval as BC-14 would; #34 reaches its consumer
    AdminId admin = admin();
    assertThat(partnerAdmin.setMoLRecommended(new PartnerId(partnerId), admin, true).isSuccess())
        .isTrue();
    assertThat(partnerAdmin.approve(new PartnerId(partnerId), admin).isSuccess()).isTrue();
    UUID onboarded =
        jdbc.sql(
                "SELECT event_id FROM partner_integration.outbox"
                    + " WHERE event_type = 'PartnerOnboarded' AND aggregate_id = :a")
            .param("a", partnerId.toString())
            .query(UUID.class)
            .single();
    await(Duration.ofSeconds(20))
        .until(() ->
            "PROCESSED"
                .equals(
                    inboxStatus(
                        "back_office", onboarded, UpstreamStandIns.PARTNER_ONBOARDED_HANDLER)));

    // Mapping saved and activated
    ResponseEntity<String> draft =
        sendRaw(
            HttpMethod.PUT, BASE + "/" + partnerId + "/data-mappings/draft", MAPPINGS, partnerStub);
    assertThat(draft.getStatusCode().value()).as(draft.getBody()).isEqualTo(200);
    ResponseEntity<String> active =
        postJson(BASE + "/" + partnerId + "/data-mappings/1/activate", null, partnerStub);
    assertThat(active.getStatusCode().value()).as(active.getBody()).isEqualTo(200);

    // First file: a compliant row; a row failing BC-07's compliance check (deadline before the
    // posting date); a compliant row whose governorate BC-02 does not know (BC-07 rejects it later)
    String good = "G-" + tag;
    String bad = "B-" + tag;
    String unknownPlace = "U-" + tag;
    ResponseEntity<String> accepted =
        upload(
            partnerId,
            partnerStub,
            csv(
                row(good, "Accountant", "PS-HBN", 30),
                row(bad, "Time traveller", "PS-HBN", -5),
                row(unknownPlace, "Nowhere clerk", "PS-NOWHERE", 30)));
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    UUID run = UUID.fromString(body(accepted).path("importRunId").asText());
    JsonNode finished = awaitRun(partnerId, run, partnerStub);
    assertThat(finished.path("status").asText()).as(finished.toString()).isEqualTo("COMPLETED");
    assertThat(finished.path("accepted").asInt()).isEqualTo(2);
    assertThat(finished.path("rejected").asInt()).isEqualTo(1);
    assertThat(finished.path("rowErrors")).hasSize(1);
    assertThat(finished.path("rowErrors").get(0).path("rowNumber").asInt()).isEqualTo(2);
    assertThat(finished.path("rowErrors").get(0).path("code").asText())
        .isEqualTo("PARTNER_INTEGRATION_SCHEMA_ORG_NONCOMPLIANT");

    // #35 (accepted rows only) reaches BC-07: the good row becomes a posting, the unknown
    // governorate is rejected by BC-07's inbox handler and creates nothing
    List<UUID> imported = importedEvents(partnerId);
    assertThat(imported).as("one #35 per accepted row, none for the row error").hasSize(2);
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          for (UUID event : imported) {
            assertThat(inboxStatus("job_posting", event, IMPORT_HANDLER))
                .isIn("PROCESSED", "REJECTED");
          }
          assertThat(
                  imported.stream()
                      .map(e -> inboxStatus("job_posting", e, IMPORT_HANDLER))
                      .sorted()
                      .toList())
              .containsExactly("PROCESSED", "REJECTED");
        });
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.job_posting WHERE partner_id = ?"
                    + " AND external_job_ref IN (?, ?)",
                partnerId,
                bad,
                unknownPlace))
        .isZero();
    Map<String, Object> posting = postingOf(partnerId, good);
    assertThat(posting.get("status")).isEqualTo("ACTIVE");
    assertThat(posting.get("source_type")).isEqualTo("PARTNER");
    assertThat(posting.get("employer_id")).isNull();
    assertThat(posting.get("title")).isEqualTo("Accountant");
    UUID postingId = (UUID) posting.get("id");
    assertThat(
            jdbc.sql(
                    "SELECT payload::text FROM job_posting.outbox"
                        + " WHERE event_type = 'JobPublished' AND aggregate_id = :a")
                .param("a", postingId.toString())
                .query(String.class)
                .list())
        .hasSize(1);
    assertThat(
            count("SELECT count(*) FROM job_posting.job_posting WHERE partner_id = ?", partnerId))
        .as("the rejected row created nothing")
        .isOne();

    // Second file, same ref, new title: BC-07 updates the same posting
    ResponseEntity<String> second =
        upload(partnerId, partnerStub, csv(row(good, "Senior Accountant", "PS-HBN", 30)));
    assertThat(second.getStatusCode().value()).as(second.getBody()).isEqualTo(202);
    JsonNode secondRun =
        awaitRun(
            partnerId, UUID.fromString(body(second).path("importRunId").asText()), partnerStub);
    assertThat(secondRun.path("status").asText()).isEqualTo("COMPLETED");
    await(Duration.ofSeconds(20))
        .untilAsserted(() ->
            assertThat(postingOf(partnerId, good).get("title")).isEqualTo("Senior Accountant"));
    assertThat(
            count("SELECT count(*) FROM job_posting.job_posting WHERE partner_id = ?", partnerId))
        .isOne();
    assertThat(postingOf(partnerId, good).get("id")).isEqualTo(postingId);
  }

  private JsonNode awaitRun(UUID partnerId, UUID run, String stub) {
    JsonNode[] last = new JsonNode[1];
    await(Duration.ofSeconds(60))
        .untilAsserted(() -> {
          ResponseEntity<String> r = get(BASE + "/" + partnerId + "/imports/" + run, stub);
          assertThat(r.getStatusCode().value()).as(r.getBody()).isEqualTo(200);
          last[0] = body(r);
          assertThat(last[0].path("status").asText()).isIn("COMPLETED", "FAILED");
        });
    return last[0];
  }

  private List<UUID> importedEvents(UUID partnerId) {
    return jdbc.sql(
            "SELECT event_id FROM partner_integration.outbox"
                + " WHERE event_type = 'JobImportedFromPartner' AND aggregate_id = :a"
                + " ORDER BY position")
        .param("a", partnerId.toString())
        .query(UUID.class)
        .list();
  }

  private Map<String, Object> postingOf(UUID partnerId, String ref) {
    return jdbc.sql(
            "SELECT id, status, source_type, employer_id, title FROM job_posting.job_posting"
                + " WHERE partner_id = :p AND external_job_ref = :r")
        .param("p", partnerId)
        .param("r", ref)
        .query()
        .singleRow();
  }

  private static String row(String ref, String title, String governorate, int deadlineInDays) {
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Hebron"));
    return String.join(
        ",",
        ref,
        title,
        "Details of " + title,
        today.format(DMY),
        today.plusDays(deadlineInDays).format(DMY),
        "Full time",
        governorate,
        "https://jobs.example.ps/j/" + ref);
  }

  private static byte[] csv(String... rows) {
    return (HEADER + "\r\n" + String.join("\r\n", rows) + "\r\n").getBytes(StandardCharsets.UTF_8);
  }

  private ResponseEntity<String> upload(UUID partnerId, String stub, byte[] content) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    headers.set(STUB_HEADER, stub);
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.parseMediaType("text/csv"));
    fileHeaders.setContentDispositionFormData("file", "jobs.csv");
    LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
    form.add(
        "file",
        new HttpEntity<>(
            new ByteArrayResource(content) {
              @Override
              public String getFilename() {
                return "jobs.csv";
              }
            },
            fileHeaders));
    return http.exchange(
        BASE + "/" + partnerId + "/imports",
        HttpMethod.POST,
        new HttpEntity<>(form, headers),
        String.class);
  }

  private ResponseEntity<String> sendRaw(HttpMethod method, String path, String json, String stub) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    headers.set(STUB_HEADER, stub);
    return http.exchange(path, method, new HttpEntity<>(json, headers), String.class);
  }

  private AdminId admin() {
    String header = adminHeader();
    return new AdminId(UUID.fromString(header.substring(0, header.indexOf(';'))));
  }
}
