package org.jobsite.jobposting.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobposting.acceptance.support.JobPostingHarness.PARTNER;
import static org.jobsite.jobposting.acceptance.support.JobPostingHarness.SOURCE_NAME;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobposting.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;
import org.jobsite.jobposting.acceptance.support.Canonical;
import org.jobsite.jobposting.acceptance.support.Codes;
import org.jobsite.jobposting.acceptance.support.FakeTaxonomyCodeChecker;
import org.jobsite.jobposting.acceptance.support.JobPostingHarness;
import org.jobsite.jobposting.acceptance.support.LogCapture;
import org.jobsite.jobposting.contracts.api.JobPostingStatusChangeView;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.jobposting.contracts.api.RequiredSkillView;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.partnerintegration.contracts.events.JobImportedFromPartner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S8 — partner import (#35, Saga §6 PartnerJobIngest step 3; US-51). The #35 record is
 * BC-08's frozen contract; deliveries go to {@code job-posting.JobImportedFromPartnerSubscriber}. A
 * business {@code Failure} returned by the subscriber is what the kernel inbox records as REJECTED
 * (KF-2); the row itself is asserted at level I (I09).
 */
@Tag("BC-07")
class PartnerImportAcceptanceTest {

  private final JobPostingHarness h = new JobPostingHarness();

  private Result<Void> importWith(String ref, Canonical c) {
    return h.importJob(ref, c.build());
  }

  private static void assertRejected(Result<Void> r, String code) {
    assertFailure(r, code);
    assertThat(r.error().kind())
        .as("REJECTED, not retried (KF-2)")
        .isNotEqualTo(ErrorKind.UNAVAILABLE);
  }

  @Test
  @DisplayName(
      "T-BC07-A09 AC-BC07-20 AC-BC07-21 INV-BC07-09 unknown (partnerId, externalJobRef): new ACTIVE posting with PartnerSource + SourceAttribution(sourceName, backlink) exposed in JobPostingView; JobPublished(employerId null, PARTNER, publishedAt, validThrough); history null->ACTIVE (PARTNER_IMPORT, partnerId)")
  void newRef() {
    LocalDate validThrough = h.today().plusDays(30);

    assertSuccess(h.importJob("R-1", h.canonical("R-1")));

    JobPostingId id = h.partnerPosting(PARTNER, "R-1");
    JobPostingView v = h.view(id);
    assertThat(v.status()).isEqualTo("ACTIVE");
    assertThat(v.sourceType()).isEqualTo("PARTNER");
    assertThat(v.partnerId()).isEqualTo(PARTNER);
    assertThat(v.employerId()).isNull();
    assertThat(v.externalJobRef()).isEqualTo("R-1");
    assertThat(v.sourceName()).isEqualTo(SOURCE_NAME);
    assertThat(v.backlinkUrl()).isEqualTo(URI.create("https://samplejobsite.ps/jobs/R-1"));
    assertThat(v.title()).isEqualTo("Accountant");
    assertThat(v.deadline()).isEqualTo(validThrough);
    assertThat(v.autoClose()).isTrue();
    assertThat(v.visibility()).isEqualTo("PUBLIC");
    assertThat(v.headcount()).isEqualTo(1);
    assertThat(v.genderRequirement()).isEqualTo("ANY");
    assertThat(v.governorate()).isEqualTo(FakeTaxonomyCodeChecker.HEBRON);
    assertThat(v.publishedAt()).isEqualTo(JobPostingHarness.T0);
    assertThat(v.searchable()).isTrue();
    assertThat(h.eventsFor(id))
        .containsExactly(
            new JobPublished(
                id, null, PostingSourceType.PARTNER, JobPostingHarness.T0, validThrough));
    JobPostingStatusChangeView first = h.history(id).get(0);
    assertThat(first.fromStatus()).isNull();
    assertThat(first.toStatus()).isEqualTo("ACTIVE");
    assertThat(first.actorType()).isEqualTo("PARTNER_IMPORT");
    assertThat(first.actorId()).isEqualTo(PARTNER.value());
  }

  @Test
  @DisplayName(
      "AC-BC07-34 U32 G-XQ-39 partner postings may omit occupation, skills, education and contract type (employmentType TEMPORARY maps to none); present codes are stored; employmentType INTERN -> TRAINING, CONTRACTOR -> PROJECT_BASED (G-XQ-38 reverse mapping)")
  void optionalStructuredFields() {
    assertSuccess(
        importWith("R-1", Canonical.compliant("R-1", h.today()).employmentType("TEMPORARY")));
    assertSuccess(
        importWith(
            "R-2",
            Canonical.compliant("R-2", h.today())
                .employmentType("INTERN")
                .structured(
                    FakeTaxonomyCodeChecker.DEVELOPER,
                    FakeTaxonomyCodeChecker.BACHELOR,
                    FakeTaxonomyCodeChecker.JAVA)));
    assertSuccess(
        importWith("R-3", Canonical.compliant("R-3", h.today()).employmentType("CONTRACTOR")));

    JobPostingView bare = h.view(h.partnerPosting(PARTNER, "R-1"));
    assertThat(bare.status()).isEqualTo("ACTIVE");
    assertThat(bare.contractType()).isNull();
    assertThat(bare.occupationCode()).isNull();
    assertThat(bare.educationLevel()).isNull();
    assertThat(bare.requiredSkills()).isEmpty();
    JobPostingView structured = h.view(h.partnerPosting(PARTNER, "R-2"));
    assertThat(structured.contractType()).isEqualTo("TRAINING");
    assertThat(structured.occupationCode()).isEqualTo(FakeTaxonomyCodeChecker.DEVELOPER);
    assertThat(structured.educationLevel()).isEqualTo(FakeTaxonomyCodeChecker.BACHELOR);
    assertThat(structured.requiredSkills())
        .extracting(RequiredSkillView::skillCode)
        .containsExactly(FakeTaxonomyCodeChecker.JAVA);
    assertThat(h.view(h.partnerPosting(PARTNER, "R-3")).contractType()).isEqualTo("PROJECT_BASED");
  }

  @Test
  @DisplayName(
      "T-BC07-A10 T-SAGA-PartnerJobIngest-05 AC-BC07-32 known ref, ACTIVE, title changed -> same posting updated, JobUpdated([title]); identical content -> no event (G-XQ-40)")
  void knownRefActive() {
    JobPostingId id = h.givenPartnerPosting("R-1");
    h.events.clear();

    assertSuccess(
        importWith("R-1", Canonical.compliant("R-1", h.today()).title("Senior Accountant")));

    assertThat(h.partnerPosting(PARTNER, "R-1")).isEqualTo(id);
    assertThat(h.postings.count()).isOne();
    assertThat(h.view(id).title()).isEqualTo("Senior Accountant");
    assertThat(h.eventsFor(id)).containsExactly(new JobUpdated(id, List.of("title")));

    h.events.clear();
    assertSuccess(
        importWith("R-1", Canonical.compliant("R-1", h.today()).title("Senior Accountant")));
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A19 T-SAGA-PartnerJobIngest-05 AC-BC07-32 known ref, EXPIRED, validThrough in the future -> renewed: ACTIVE, history EXPIRED->ACTIVE (PARTNER_IMPORT), JobPublished(new deadline); EXPIRED with a past validThrough -> silent update, stays EXPIRED")
  void expiredRenewedByImport() {
    assertSuccess(
        importWith(
            "R-1", Canonical.compliant("R-1", h.today()).validThrough(h.today().plusDays(1))));
    assertSuccess(
        importWith(
            "R-2", Canonical.compliant("R-2", h.today()).validThrough(h.today().plusDays(1))));
    JobPostingId renewed = h.partnerPosting(PARTNER, "R-1");
    JobPostingId silent = h.partnerPosting(PARTNER, "R-2");
    Instant firstPublished = h.view(renewed).publishedAt();
    h.clock.advance(Duration.ofDays(2));
    h.expiryRunner.runOnce();
    assertThat(h.view(renewed).status()).isEqualTo("EXPIRED");
    assertThat(h.view(silent).status()).isEqualTo("EXPIRED");
    h.events.clear();
    LocalDate newDeadline = h.today().plusDays(20);

    assertSuccess(
        importWith("R-1", Canonical.compliant("R-1", h.today()).validThrough(newDeadline)));
    Canonical past = Canonical.compliant("R-2", h.today()).title("Accountant (closed)");
    past.datePosted = h.today().minusDays(10);
    past.validThrough = h.today().minusDays(1);
    assertSuccess(importWith("R-2", past));

    assertThat(h.view(renewed).status()).isEqualTo("ACTIVE");
    assertThat(h.view(renewed).deadline()).isEqualTo(newDeadline);
    List<JobPostingStatusChangeView> history = h.history(renewed);
    JobPostingStatusChangeView last = history.get(history.size() - 1);
    assertThat(last.fromStatus()).isEqualTo("EXPIRED");
    assertThat(last.toStatus()).isEqualTo("ACTIVE");
    assertThat(last.actorType()).isEqualTo("PARTNER_IMPORT");
    assertThat(last.actorId()).isEqualTo(PARTNER.value());
    assertThat(h.eventsFor(renewed))
        .containsExactly(
            new JobPublished(
                renewed, null, PostingSourceType.PARTNER, firstPublished, newDeadline));
    assertThat(h.view(silent).status()).isEqualTo("EXPIRED");
    assertThat(h.view(silent).title()).isEqualTo("Accountant (closed)");
    assertThat(h.eventsFor(silent)).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A20 T-SAGA-PartnerJobIngest-05 AC-BC07-32 known ref, SUSPENDED -> fields updated, status unchanged, no event (a PAUSED partner posting is not reachable through the API)")
  void suspendedSilentUpdate() {
    JobPostingId id = h.givenPartnerPosting("R-1");
    h.givenSuspended(id);
    h.events.clear();

    assertSuccess(
        importWith("R-1", Canonical.compliant("R-1", h.today()).title("Chief Accountant")));

    assertThat(h.view(id).title()).isEqualTo("Chief Accountant");
    assertThat(h.view(id).status()).isEqualTo("SUSPENDED");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A21 T-SAGA-PartnerJobIngest-05 AC-BC07-32 AC-BC07-33 INV-BC07-15 known ref, ARCHIVED -> JOB_POSTING_PARTNER_POSTING_ARCHIVED (rejected, not retried); metric +1 with that code; posting unchanged; no event")
  void archivedRejected() {
    JobPostingId id = h.givenPartnerPosting("R-1");
    h.givenSuspended(id);
    assertSuccess(h.moderation.remove(id, JobPostingHarness.ADMIN, "fraudulent partner advert"));
    h.events.clear();

    Result<Void> r = importWith("R-1", Canonical.compliant("R-1", h.today()).title("Back again"));

    assertRejected(r, Codes.PARTNER_POSTING_ARCHIVED);
    assertThat(h.importMetrics.rejectedCodes()).containsExactly(Codes.PARTNER_POSTING_ARCHIVED);
    assertThat(h.view(id).status()).isEqualTo("ARCHIVED");
    assertThat(h.view(id).title()).isEqualTo("Accountant");
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC07-A11 AC-BC07-33 G-XQ-41 a non-compliant canonical job -> JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT (rejected, not retried), nothing saved, metric jobposting_partner_import_rejected_total{code} +1, one WARN with eventId and code but no advert text or source name; no event back to BC-08")
  void nonCompliantRejected() {
    Canonical c = Canonical.compliant("R-1", h.today()).title(" ");
    EventEnvelope<JobImportedFromPartner> envelope = h.imported(PARTNER, "R-1", c.build());

    Result<Void> r;
    List<LogCapture.Line> warnings;
    List<String> texts;
    try (LogCapture logs = new LogCapture()) {
      r = h.deliverImport(envelope);
      warnings = logs.warningsContaining(envelope.eventId().toString());
      texts = logs.texts();
    }

    assertRejected(r, Codes.SCHEMA_ORG_NONCOMPLIANT);
    assertThat(h.postings.count()).isZero();
    assertThat(h.importMetrics.rejectedCodes()).containsExactly(Codes.SCHEMA_ORG_NONCOMPLIANT);
    assertThat(h.events.events()).isEmpty();
    assertThat(warnings).hasSize(1);
    assertThat(warnings.get(0).message()).contains(Codes.SCHEMA_ORG_NONCOMPLIANT);
    assertThat(texts)
        .noneMatch(t ->
            t.contains("Keep the books")
                || t.contains(SOURCE_NAME)
                || t.contains("Partner Trading Co"));
  }

  @Test
  @DisplayName(
      "T-SAGA-PartnerJobIngest-04 AC-BC07-33 INV-BC07-08 a #35 with an inactive skill code -> JOB_POSTING_INACTIVE_TAXONOMY_CODE, metric +1, no posting; then a valid #35 of the same partner is processed (REJECTED does not block)")
  void inactiveCodeThenValid() {
    h.taxonomy.retireSkill(FakeTaxonomyCodeChecker.WELDING);

    Result<Void> first =
        importWith(
            "R-1",
            Canonical.compliant("R-1", h.today())
                .structured(null, null, FakeTaxonomyCodeChecker.WELDING));
    Result<Void> second = importWith("R-2", Canonical.compliant("R-2", h.today()));

    assertRejected(first, Codes.INACTIVE_TAXONOMY_CODE);
    assertSuccess(second);
    assertThat(h.importMetrics.rejectedCodes()).containsExactly(Codes.INACTIVE_TAXONOMY_CODE);
    assertThat(h.postings.count()).isOne();
    assertThat(h.view(h.partnerPosting(PARTNER, "R-2")).status()).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName(
      "Q-BC07-P22 new import rejections: canonical identifier different from the event's externalJobRef -> JOB_POSTING_VALIDATION_FAILED; validThrough not after today -> JOB_POSTING_DEADLINE_NOT_IN_FUTURE; nothing saved")
  void otherRejections() {
    Canonical mismatch = Canonical.compliant("R-1", h.today());
    mismatch.identifier = "R-OTHER";
    Canonical lapsed = Canonical.compliant("R-2", h.today());
    lapsed.datePosted = h.today().minusDays(5);
    lapsed.validThrough = h.today();

    assertRejected(importWith("R-1", mismatch), Codes.VALIDATION_FAILED);
    assertRejected(importWith("R-2", lapsed), Codes.DEADLINE_NOT_IN_FUTURE);

    assertThat(h.postings.count()).isZero();
    assertThat(h.importMetrics.rejectedCodes())
        .containsExactly(Codes.VALIDATION_FAILED, Codes.DEADLINE_NOT_IN_FUTURE);
  }

  @Test
  @DisplayName("AC-BC07-29 the same #35 envelope delivered twice: one posting, one JobPublished")
  void duplicateDelivery() {
    EventEnvelope<JobImportedFromPartner> envelope = h.imported(PARTNER, "R-1", h.canonical("R-1"));

    assertSuccess(h.deliverImport(envelope));
    assertSuccess(h.deliverImport(envelope));

    assertThat(h.postings.count()).isOne();
    assertThat(h.events.eventsOfType(JobPublished.class)).hasSize(1);
    assertThat(h.events.events()).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC07-30 JobPostingSchemaCompliance.check gives the same verdict as the import path for the same partner canonical job (compliant <=> imported; non-compliant <=> JOB_POSTING_SCHEMA_ORG_NONCOMPLIANT)")
  void sameVerdictAsImport() {
    Map<String, Consumer<Canonical>> variants = new java.util.LinkedHashMap<>();
    variants.put("compliant", c -> {});
    variants.put("no url", c -> c.url = null);
    variants.put("no validThrough", c -> c.validThrough = null);
    variants.put("no employmentType", c -> c.employmentType = List.of());
    variants.put("no hiring organisation", c -> c.hiringOrganizationName = " ");
    variants.put("telecommute", Canonical::telecommute);
    variants.put("temporary", c -> c.employmentType("TEMPORARY"));
    int n = 0;
    for (Map.Entry<String, Consumer<Canonical>> variant : variants.entrySet()) {
      String ref = "V-" + (++n);
      Canonical c = Canonical.compliant(ref, h.today());
      variant.getValue().accept(c);
      CanonicalJobPosting job = c.build();

      boolean compliant = h.compliance.check(job).compliant();
      Result<Void> imported =
          h.deliverImport(
              h.envelopes.envelope(
                  new JobImportedFromPartner(
                      PARTNER,
                      ref,
                      job,
                      URI.create("https://samplejobsite.ps/jobs/" + ref),
                      SOURCE_NAME)));

      assertThat(imported.isSuccess()).as(variant.getKey()).isEqualTo(compliant);
      if (!compliant) {
        assertThat(imported.error().code())
            .as(variant.getKey())
            .isEqualTo(Codes.SCHEMA_ORG_NONCOMPLIANT);
      }
    }
    assertThat(h.postings.count()).isEqualTo(3);
  }
}
