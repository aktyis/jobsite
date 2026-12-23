package org.jobsite.jobposting.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.integration.support.JobPostingIntegrationTest;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S8 — #35 through the kernel inbox (I05, I09; KF-2, G-XQ-41, Q-BC07-P04). */
class PartnerImportIT extends JobPostingIntegrationTest {

  private long postingsOf(PartnerId partner) {
    return count(
        "SELECT count(*) FROM job_posting.job_posting WHERE partner_id = ?", partner.value());
  }

  private long inboxRows(EventEnvelope<?> envelope) {
    return count("SELECT count(*) FROM job_posting.inbox WHERE event_id = ?", envelope.eventId());
  }

  private static CanonicalJobPosting withoutUrl(CanonicalJobPosting c) {
    return new CanonicalJobPosting(
        c.title(),
        c.description(),
        c.inLanguage(),
        c.datePosted(),
        c.validThrough(),
        c.employmentType(),
        c.hiringOrganizationName(),
        c.jobLocation(),
        c.jobLocationType(),
        c.occupationalCategory(),
        c.skills(),
        c.educationRequirements(),
        c.experienceMinYears(),
        c.experienceMaxYears(),
        c.baseSalaryMin(),
        c.baseSalaryMax(),
        c.salaryCurrency(),
        c.totalJobOpenings(),
        null,
        c.identifier());
  }

  @Test
  @DisplayName(
      "T-BC07-I05 AC-BC07-29 the same JobImportedFromPartner eventId delivered twice: one posting, one outbox JobPublished, one inbox row (PROCESSED); source attribution stored")
  void duplicateDelivery() {
    PartnerId partner = new PartnerId(UUID.randomUUID());
    EventEnvelope<JobImportedFromPartner> envelope = imported(partner, "I05-1", canonical("I05-1"));

    deliver(PARTNER_INTEGRATION, envelope);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(envelope, IMPORT_HANDLER)));
    deliver(PARTNER_INTEGRATION, envelope);
    // barrier: a distinct marker envelope delivered after the duplicate is processed too, so the
    // duplicate has been handled (and dropped) by then
    EventEnvelope<JobImportedFromPartner> marker =
        imported(new PartnerId(UUID.randomUUID()), "I05-marker", canonical("I05-marker"));
    deliver(PARTNER_INTEGRATION, marker);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(marker, IMPORT_HANDLER)));

    assertThat(postingsOf(partner)).isOne();
    JobPostingId id = new JobPostingId(partnerPostingId(partner, "I05-1"));
    assertThat(outboxCount("JobPublished", id)).isOne();
    assertThat(inboxRows(envelope)).isOne();
    assertThat(status(id)).isEqualTo("ACTIVE");
    assertThat(postingColumn(id, "source_type")).isEqualTo("PARTNER");
    assertThat(postingColumn(id, "source_name")).isEqualTo(SOURCE_NAME);
    assertThat(postingColumn(id, "backlink_url")).isEqualTo("https://samplejobsite.ps/jobs/I05-1");
    assertThat(postingColumn(id, "employer_id")).isNull();
    assertThat(postingColumn(id, "hiring_organization_name")).isEqualTo("Partner Trading Co");
  }

  @Test
  @DisplayName(
      "T-BC07-I09 AC-BC07-33 T-SAGA-PartnerJobIngest-04 a non-compliant #35: no job_posting row, no outbox row; the inbox row is committed REJECTED with last_error starting JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT and no advert text; a later valid #35 of the same partner is processed")
  void rejectedImport() {
    PartnerId partner = new PartnerId(UUID.randomUUID());
    EventEnvelope<JobImportedFromPartner> bad =
        envelopes.envelope(
            new JobImportedFromPartner(
                partner,
                "I09-1",
                withoutUrl(canonical("I09-1")),
                URI.create("https://samplejobsite.ps/jobs/I09-1"),
                SOURCE_NAME));

    deliver(PARTNER_INTEGRATION, bad);
    await(Duration.ofSeconds(20)).until(() -> "REJECTED".equals(inboxStatus(bad, IMPORT_HANDLER)));

    Map<String, Object> row = inboxRow(bad, IMPORT_HANDLER);
    assertThat((String) row.get("last_error")).startsWith("JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT");
    assertThat((String) row.get("last_error"))
        .doesNotContain("Keep the books")
        .doesNotContain(SOURCE_NAME)
        .doesNotContain("Partner Trading Co");
    assertThat(postingsOf(partner)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM job_posting.outbox WHERE payload::text LIKE ?",
                "%" + partner.value() + "%"))
        .isZero();

    EventEnvelope<JobImportedFromPartner> good = imported(partner, "I09-2", canonical("I09-2"));
    deliver(PARTNER_INTEGRATION, good);
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus(good, IMPORT_HANDLER)));
    assertThat(postingsOf(partner)).isOne();
  }
}
