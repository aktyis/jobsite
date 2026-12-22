package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jobsite.partnerintegration.integration.support.PartnerIntegrationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — ImportRunWorker end to end on PostgreSQL (I05, I10, I12; package §14.1 steps 3-7;
 * Q-BC08-P10, P14).
 */
class ImportWorkerIT extends PartnerIntegrationIntegrationTest {

  /** R18 denylist (Foundations §4, FND-Q13), compared case-insensitively. */
  private static final Set<String> PII_KEYS =
      Set.of(
          "name",
          "firstname",
          "lastname",
          "fullname",
          "email",
          "emailaddress",
          "phone",
          "mobile",
          "mobilenumber",
          "address",
          "nationalid",
          "idnumber",
          "dateofbirth",
          "birthdate",
          "cvtext",
          "resumetext",
          "password");

  private static List<String> keys(JsonNode node) {
    List<String> out = new ArrayList<>();
    if (node.isObject()) {
      for (Map.Entry<String, JsonNode> e : node.properties()) {
        out.add(e.getKey());
        out.addAll(keys(e.getValue()));
      }
    } else if (node.isArray()) {
      node.forEach(n -> out.addAll(keys(n)));
    }
    return out;
  }

  @Test
  @DisplayName(
      "T-BC08-I12 AC-BC08-14 ImportRunWorker with the real DB: QUEUED (file_content stored) -> processNext -> COMPLETED with started_at and finished_at, counts, file_content cleared; external_job_reference rows with a 64-hex hash; one #35 outbox row per accepted row")
  void endToEnd() {
    Partner p = importReady();
    String a = "IT-" + tag();
    String b = "IT-" + tag();
    UUID run = queue(p, csv(row(a, "Accountant"), row(b, "Driver")));

    assertThat(runColumn(run, "status")).isEqualTo("QUEUED");
    assertThat(runColumn(run, "file_content")).isNotNull();
    assertThat(runColumn(run, "started_at")).isNull();
    assertThat(runColumn(run, "total_rows")).isEqualTo(2);

    processUntilDone(run);

    assertThat(runColumn(run, "status")).isEqualTo("COMPLETED");
    assertThat(runColumn(run, "started_at")).isNotNull();
    assertThat(runColumn(run, "finished_at")).isNotNull();
    assertThat(runColumn(run, "file_content")).isNull();
    assertThat(runColumn(run, "accepted")).isEqualTo(2);
    assertThat(runColumn(run, "rejected")).isEqualTo(0);
    assertThat(runColumn(run, "unchanged")).isEqualTo(0);
    assertThat(
            jdbc.sql(
                    "SELECT last_payload_hash FROM partner_integration.external_job_reference"
                        + " WHERE partner_id = :p ORDER BY external_job_ref")
                .param("p", p.id().value())
                .query(String.class)
                .list())
        .hasSize(2)
        .allSatisfy(h -> assertThat(h.trim()).matches("[0-9a-f]{64}"));
    assertThat(outboxCount("JobImportedFromPartner", p.id())).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC08-I12 AC-BC08-13 §5.4 on the real DB: the same file again -> unchanged 1, accepted 0, no new outbox row, reference untouched; later the row CHANGED -> accepted, new outbox row, first_imported_at kept, last_imported_at = the new clock instant, last_payload_hash replaced")
  void secondRunUnchanged() {
    Partner p = importReady();
    String a = "IT-" + tag();
    byte[] file = csv(row(a, "Accountant"));
    processUntilDone(queue(p, file));
    Reference first = reference(p, a);
    assertThat(first.firstImportedAt()).isNotNull();
    assertThat(first.hash()).isNotNull();

    clock.advance(Duration.ofMinutes(5));
    UUID second = queue(p, file);
    processUntilDone(second);

    assertThat(runColumn(second, "unchanged")).isEqualTo(1);
    assertThat(runColumn(second, "accepted")).isEqualTo(0);
    assertThat(outboxCount("JobImportedFromPartner", p.id())).isOne();
    assertThat(reference(p, a)).isEqualTo(first);

    clock.advance(Duration.ofMinutes(5));
    Timestamp changedAt = Timestamp.from(clock.instant());
    UUID third = queue(p, csv(row(a, "Senior Accountant")));
    processUntilDone(third);

    assertThat(runColumn(third, "accepted")).isEqualTo(1);
    assertThat(outboxCount("JobImportedFromPartner", p.id())).isEqualTo(2);
    Reference updated = reference(p, a);
    assertThat(updated.firstImportedAt()).isEqualTo(first.firstImportedAt());
    assertThat(updated.hash()).isNotEqualTo(first.hash()).matches("[0-9a-f]{64}");
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.external_job_reference"
                    + " WHERE partner_id = ? AND external_job_ref = ? AND last_imported_at = ?"
                    + " AND first_imported_at < last_imported_at",
                p.id().value(),
                a,
                changedAt))
        .isOne();
  }

  /** The reference row of {@code ref}, compared as text so no driver type mapping matters. */
  private Reference reference(Partner p, String ref) {
    return jdbc.sql(
            "SELECT first_imported_at::text AS f, last_imported_at::text AS l,"
                + " trim(last_payload_hash) AS h FROM partner_integration.external_job_reference"
                + " WHERE partner_id = :p AND external_job_ref = :r")
        .param("p", p.id().value())
        .param("r", ref)
        .query((rs, n) -> new Reference(rs.getString("f"), rs.getString("l"), rs.getString("h")))
        .optional()
        .orElseThrow(() -> new AssertionError("no external_job_reference row for " + ref));
  }

  private record Reference(String firstImportedAt, String lastImportedAt, String hash) {}

  @Test
  @DisplayName(
      "T-BC08-I05 Q-BC08-P10 the transaction of row 2 fails (forced on its external_job_reference insert): rows 1 and 3 are committed with their outbox rows and hashes; row 2 has no outbox row and no hash and is recorded as import_row_error PARTNER_INTEGRATION_ROW_FAILED; the run completes")
  void rowTransactionFailure() throws Exception {
    Partner p = importReady();
    String r1 = "IT-" + tag();
    String r2 = "IT-" + tag();
    String r3 = "IT-" + tag();
    Runnable drop = failInsert("external_job_reference", "NEW.external_job_ref = '" + r2 + "'");
    UUID run;
    try {
      run = queue(p, csv(row(r1, "Accountant"), row(r2, "Driver"), row(r3, "Nurse")));
      processUntilDone(run);
    } finally {
      drop.run();
    }

    assertThat(runColumn(run, "status")).isEqualTo("COMPLETED");
    assertThat(runColumn(run, "accepted")).isEqualTo(2);
    assertThat(runColumn(run, "rejected")).isEqualTo(1);
    assertThat(importedPayload(p.id(), r1)).isNotNull();
    assertThat(importedPayload(p.id(), r2)).isNull();
    assertThat(importedPayload(p.id(), r3)).isNotNull();
    assertThat(
            jdbc.sql(
                    "SELECT external_job_ref FROM partner_integration.external_job_reference"
                        + " WHERE partner_id = :p")
                .param("p", p.id().value())
                .query(String.class)
                .list())
        .containsExactlyInAnyOrder(r1, r3);
    assertThat(
            jdbc.sql(
                    "SELECT row_number || ' ' || code FROM partner_integration.import_row_error"
                        + " WHERE import_run_id = :r")
                .param("r", run)
                .query(String.class)
                .list())
        .containsExactly("2 PARTNER_INTEGRATION_ROW_FAILED");
    assertThat(
            jdbc.sql(
                    "SELECT message FROM partner_integration.import_row_error WHERE import_run_id = :r")
                .param("r", run)
                .query(String.class)
                .single())
        .doesNotContain("forced rollback")
        .doesNotContain("Driver");
  }

  @Test
  @DisplayName(
      "T-BC08-I10 AC-BC08-16 #35 outbox payload JSON: partnerId as UUID string, externalJobRef, canonicalJob serialized from the kernel record (title, dates as ISO strings, employmentType array, jobLocation, url, identifier), sourceUrl, sourceName present; aggregate_type PartnerJobSite, aggregate_id = partnerId; no personal-data key and no contact value")
  void payload() throws Exception {
    Partner p = importReady();
    String ref = "IT-" + tag();
    processUntilDone(queue(p, csv(row(ref, "Accountant"))));

    JsonNode json = importedPayload(p.id(), ref);

    assertThat(json).isNotNull();
    assertThat(json.path("partnerId").isTextual()).isTrue();
    assertThat(json.path("partnerId").asText()).isEqualTo(p.id().value().toString());
    assertThat(json.path("externalJobRef").asText()).isEqualTo(ref);
    assertThat(json.path("sourceUrl").asText()).isEqualTo("https://jobs.example.ps/j/" + ref);
    String host = p.website().substring("https://".length());
    assertThat(json.path("sourceName").asText()).isEqualTo(host);
    JsonNode job = json.path("canonicalJob");
    assertThat(job.isObject()).isTrue();
    assertThat(job.path("title").asText()).isEqualTo("Accountant");
    assertThat(job.path("description").asText()).isEqualTo("Details of Accountant");
    assertThat(job.path("datePosted").asText()).isEqualTo("2026-12-01");
    assertThat(job.path("validThrough").asText()).isEqualTo("2026-12-31");
    assertThat(job.path("employmentType").isArray()).isTrue();
    assertThat(job.path("employmentType").get(0).asText()).isEqualTo("FULL_TIME");
    assertThat(job.path("hiringOrganizationName").asText()).isEqualTo(host);
    assertThat(job.path("jobLocation").path("governorate").asText()).isEqualTo("Hebron");
    assertThat(job.path("url").asText()).isEqualTo("https://jobs.example.ps/j/" + ref);
    assertThat(job.path("identifier").asText()).isEqualTo(ref);
    assertThat(
            count(
                "SELECT count(*) FROM partner_integration.outbox WHERE event_type ="
                    + " 'JobImportedFromPartner' AND aggregate_type = 'PartnerJobSite'"
                    + " AND aggregate_id = ? AND event_version = 1",
                p.id().value().toString()))
        .isOne();
    assertThat(keys(json))
        .allSatisfy(k -> assertThat(PII_KEYS).doesNotContain(k.toLowerCase(Locale.ROOT)));
    assertThat(json.toString())
        .doesNotContain(CONTACT_NAME)
        .doesNotContain(CONTACT_EMAIL)
        .doesNotContain(CONTACT_PHONE);
  }
}
