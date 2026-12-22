package org.jobsite.cvjobanalysis.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.integration.support.ScriptedLanguageModel.token;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.contracts.api.ExtractedFieldView;
import org.jobsite.cvjobanalysis.domain.model.ExtractedField;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ParseStatus;
import org.jobsite.cvjobanalysis.domain.model.ParsedResume;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.model.ReviewState;
import org.jobsite.cvjobanalysis.integration.support.CvJobAnalysisIntegrationTest;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.events.ParsedInformationCorrected;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slices S1 and S2 against the real database and the kernel inbox / outbox. */
class ParseResumeIT extends CvJobAnalysisIntegrationTest {

  private static final String PERSON = "Layla Haddad";
  private static final String EDUCATION = "BSc Accounting";
  private static final String JOB = "Accountant at Acme";
  private static final String CV =
      token(FieldSection.PERSONAL, 90, PERSON)
          + " "
          + token(FieldSection.EDUCATION, 85, EDUCATION)
          + " "
          + token(FieldSection.EXPERIENCE, 85, JOB)
          + " "
          + token(FieldSection.SKILL, 85, "Excel")
          + " "
          + token(FieldSection.SKILL, 65, "Bookkeeping");

  @Test
  @DisplayName(
      "T-BC09-I04 AC-BC09-01 a successful ParseResume commits the parsed_resume row, its fields and exactly one ResumeParsed outbox row (aggregate_id = jobSeekerId) together")
  void parseCommitsRowsAndEvent() {
    JobSeekerId seeker = newSeeker();

    Upload u = uploadCv(seeker, CV);

    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE resume_id = ? AND status = 'PARSED'",
                u.resumeId()))
        .isOne();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.extracted_field f JOIN"
                    + " cv_job_analysis.parsed_resume p ON p.id = f.parsed_resume_id WHERE p.resume_id = ?",
                u.resumeId()))
        .isEqualTo(5);
    assertThat(outboxCount("ResumeParsed", seeker.value().toString())).isOne();
    assertThat(outboxCount("ResumeParsingFailed", seeker.value().toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC09-I04 the parse is atomic: when the outbox insert fails neither the parsed_resume row nor an outbox row exists, and the message stays in the inbox for a retry")
  void parseIsAtomic() {
    JobSeekerId seeker = newSeeker();
    Runnable drop = failOutboxInsert("ResumeParsed", seeker.value().toString());
    try {
      Upload u = deliverCv(seeker, CV);
      awaitAttempted(u.envelope(), ON_RESUME_UPLOADED);

      assertThat(inboxStatus(u.envelope(), ON_RESUME_UPLOADED)).isNotEqualTo("PROCESSED");
      assertThat(
              count(
                  "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE resume_id = ?",
                  u.resumeId()))
          .isZero();
      assertThat(
              count(
                  "SELECT count(*) FROM cv_job_analysis.extracted_field f JOIN cv_job_analysis.parsed_resume p ON p.id = f.parsed_resume_id WHERE p.job_seeker_id = ?",
                  seeker.value()))
          .isZero();
      assertThat(outboxCount("ResumeParsed", seeker.value().toString())).isZero();
    } finally {
      drop.run();
    }
  }

  @Test
  @DisplayName(
      "T-BC09-I05 AC-BC09-05 an unavailable extractor leaves no parsed_resume row and no outbox row; the inbox keeps the message for a retry and records the error code only")
  void unavailableExtractorLeavesNothing() {
    JobSeekerId seeker = newSeeker();
    extractor.down(true);
    Upload u;
    try {
      u = deliverCv(seeker, CV);
      awaitAttempted(u.envelope(), ON_RESUME_UPLOADED);
      String status = inboxStatus(u.envelope(), ON_RESUME_UPLOADED);
      assertThat(status).isNotEqualTo("PROCESSED").isNotEqualTo("REJECTED");
      assertThat(
              count(
                  "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE resume_id = ?",
                  u.resumeId()))
          .isZero();
      assertThat(outboxCount("ResumeParsed", seeker.value().toString())).isZero();
      assertThat(outboxCount("ResumeParsingFailed", seeker.value().toString())).isZero();
      Object lastError = inboxRow(u.envelope(), ON_RESUME_UPLOADED).get("last_error");
      assertThat(String.valueOf(lastError)).doesNotContain(PERSON).doesNotContain("Excel");
    } finally {
      extractor.down(false);
    }
  }

  @Test
  @DisplayName(
      "T-BC09-I06 K-60 the same ResumeUploaded envelope delivered twice runs the handler once: one parsed_resume row, one ResumeParsed")
  void duplicateDeliveryRunsOnce() {
    JobSeekerId seeker = newSeeker();
    Upload u = deliverCv(seeker, CV);
    deliver(JOB_SEEKER_PROFILE, u.envelope());
    awaitInbox(u.envelope(), ON_RESUME_UPLOADED, "PROCESSED");

    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.parsed_resume WHERE resume_id = ?",
                u.resumeId()))
        .isOne();
    assertThat(outboxCount("ResumeParsed", seeker.value().toString())).isOne();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.inbox WHERE event_id = ? AND handler_name = ?",
                u.envelope().eventId(),
                ON_RESUME_UPLOADED))
        .isOne();
  }

  @Test
  @DisplayName(
      "T-BC09-I11 K-55 a ResumeUploaded entering the inbox leads to a ResumeParsed outbox row that is relayed (PUBLISHED) shortly after, with no consumer needed")
  void endToEnd() {
    JobSeekerId seeker = newSeeker();

    uploadCv(seeker, CV);

    await(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(
                    count(
                        "SELECT count(*) FROM cv_job_analysis.outbox WHERE event_type ="
                            + " 'ResumeParsed' AND aggregate_id = ? AND status = 'PUBLISHED'",
                        seeker.value().toString()))
                .isOne());
  }

  @Test
  @DisplayName(
      "T-BC09-I12 AC-BC09-22 the ResumeParsed payload has exactly the seven keys, taxonomyVersion is a JSON number (CX-03) and no CV text appears in it")
  void payloadShape() throws Exception {
    JobSeekerId seeker = newSeeker();
    Upload u = uploadCv(seeker, CV);

    JsonNode payload = outboxPayload("ResumeParsed", seeker.value().toString());

    List<String> keys = new ArrayList<>();
    payload.fieldNames().forEachRemaining(keys::add);
    assertThat(keys)
        .containsExactlyInAnyOrder(
            "jobSeekerId",
            "resumeId",
            "parsedResumeId",
            "detectedLanguage",
            "taxonomyVersion",
            "fieldCount",
            "needsReviewCount");
    assertThat(payload.get("taxonomyVersion").isNumber()).isTrue();
    assertThat(payload.get("taxonomyVersion").asLong())
        .isEqualTo(taxonomy.currentVersion().value());
    assertThat(payload.get("fieldCount").asInt()).isEqualTo(5);
    assertThat(payload.get("needsReviewCount").asInt()).isEqualTo(1);
    assertThat(payload.get("detectedLanguage").asText()).isEqualTo("EN");
    assertThat(payload.get("resumeId").asText()).isEqualTo(u.resumeId().toString());
    String text = payload.toString();
    for (String fixture : List.of(PERSON, EDUCATION, JOB, "Excel", "Bookkeeping", "Curriculum")) {
      assertThat(text).doesNotContain(fixture);
    }
    long inboxCvLeaks =
        count(
            "SELECT count(*) FROM cv_job_analysis.outbox WHERE payload::text LIKE ?",
            "%" + PERSON + "%");
    assertThat(inboxCvLeaks).as("no outbox row of the module holds CV text").isZero();
  }

  @Test
  @DisplayName(
      "T-BC09-I13 AC-BC09-22 the ParsedResumeReader facade returns the persisted fields in ordinal order; an unknown id gives an empty list")
  void readerFacadeAgainstTheDatabase() {
    JobSeekerId seeker = newSeeker();
    Upload u = uploadCv(seeker, CV);
    UUID parsed = parsedResumeIdOf(u.resumeId());

    List<ExtractedFieldView> fields = parsedResumeReader.findExtractedFields(parsed);

    assertThat(fields)
        .extracting(ExtractedFieldView::rawValue)
        .containsExactly(PERSON, EDUCATION, JOB, "Excel", "Bookkeeping");
    assertThat(fields)
        .extracting(ExtractedFieldView::section)
        .containsExactly("PERSONAL", "EDUCATION", "EXPERIENCE", "SKILL", "SKILL");
    assertThat(fields)
        .extracting(ExtractedFieldView::normalizedValue)
        .containsExactly(null, null, null, "S-EXCEL", "S-ACCOUNTING");
    assertThat(fields)
        .extracting(ExtractedFieldView::confidence)
        .containsExactly(90, 85, 85, 85, 65);
    assertThat(fields)
        .extracting(ExtractedFieldView::needsReview)
        .containsExactly(false, false, false, false, true);
    assertThat(parsedResumeReader.findExtractedFields(UUID.randomUUID())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-I02 a ParsedResume with 7 fields, one of them corrected, survives save and load: order, flags, original value and confidence, correction")
  void roundTripWithCorrection() {
    JobSeekerId seeker = newSeeker();
    String cv =
        String.join(
            " ",
            token(FieldSection.PERSONAL, 90, "Layla Haddad"),
            token(FieldSection.CONTACT, 90, "layla@example.test"),
            token(FieldSection.EDUCATION, 85, EDUCATION),
            token(FieldSection.EXPERIENCE, 85, JOB),
            token(FieldSection.SKILL, 60, "Excell"),
            token(FieldSection.CERTIFICATION, 80, "CPA"),
            token(FieldSection.ACHIEVEMENT, 75, "Employee of the year"));
    Upload u = uploadCv(seeker, cv);
    UUID parsed = parsedResumeIdOf(u.resumeId());
    List<ExtractedFieldView> before = parsedResumeReader.findExtractedFields(parsed);
    assertThat(before).hasSize(7);
    UUID corrected = before.get(4).fieldId();
    seekerProfiles.decisions(
        seeker, u.resumeId(), new ParseDecisionDto(corrected, "CORRECTED", "Microsoft Excel"));
    var env =
        envelopes.envelope(
            new ParsedInformationCorrected(seeker, u.resumeId(), List.of(corrected)));

    deliver(JOB_SEEKER_PROFILE, env);
    awaitInbox(env, ON_CORRECTED_FEEDBACK, "PROCESSED");

    ParsedResume p =
        parsedResumeRepository.findByResumeId(new ResumeId(u.resumeId())).orElseThrow();
    assertThat(p.status()).isEqualTo(ParseStatus.PARSED);
    assertThat(p.extractedFields()).hasSize(7);
    assertThat(p.extractedFields())
        .extracting(ExtractedField::rawValue)
        .containsExactly(
            "Layla Haddad",
            "layla@example.test",
            EDUCATION,
            JOB,
            "Excell",
            "CPA",
            "Employee of the year");
    ExtractedField f = p.extractedFields().get(4);
    assertThat(f.reviewState()).isEqualTo(ReviewState.CORRECTED);
    assertThat(f.correction().correctedValue()).isEqualTo("Microsoft Excel");
    assertThat(f.confidence().value()).isEqualTo(60);
    assertThat(f.needsReview()).isTrue();
    assertThat(p.extractedFields().get(0).reviewState()).isEqualTo(ReviewState.SUGGESTED);
    Map<String, Object> row =
        jdbc.sql(
                "SELECT raw_value, corrected_value, review_state, confidence, needs_review,"
                    + " decided_at FROM cv_job_analysis.extracted_field WHERE id = :id")
            .param("id", corrected)
            .query()
            .singleRow();
    assertThat(row.get("raw_value")).isEqualTo("Excell");
    assertThat(row.get("corrected_value")).isEqualTo("Microsoft Excel");
    assertThat(row.get("review_state")).isEqualTo("CORRECTED");
    assertThat(((Number) row.get("confidence")).intValue()).isEqualTo(60);
    assertThat(row.get("needs_review")).isEqualTo(true);
    assertThat(row.get("decided_at")).isNotNull();
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.extracted_field WHERE parsed_resume_id = ? AND review_state = 'SUGGESTED'",
                parsed))
        .isEqualTo(6);
  }

  @Test
  @DisplayName(
      "T-BC09-I05 a French CV is stored as FAILED(LANGUAGE_UNSUPPORTED) with its ResumeParsingFailed outbox row and no fields")
  void failedParseIsStored() throws Exception {
    JobSeekerId seeker = newSeeker();

    Upload u =
        uploadCv(seeker, "Curriculum vitae [LANG=FR] " + token(FieldSection.SKILL, 85, "Excel"));

    Map<String, Object> row =
        jdbc.sql(
                "SELECT status, failure_reason FROM cv_job_analysis.parsed_resume WHERE resume_id = :r")
            .param("r", u.resumeId())
            .query()
            .singleRow();
    assertThat(row.get("status")).isEqualTo("FAILED");
    assertThat(row.get("failure_reason")).isEqualTo("LANGUAGE_UNSUPPORTED");
    assertThat(
            count(
                "SELECT count(*) FROM cv_job_analysis.extracted_field WHERE parsed_resume_id = ?",
                parsedResumeIdOf(u.resumeId())))
        .isZero();
    assertThat(outboxCount("ResumeParsingFailed", seeker.value().toString())).isOne();
    assertThat(
            outboxPayload("ResumeParsingFailed", seeker.value().toString()).get("reason").asText())
        .isEqualTo("LANGUAGE_UNSUPPORTED");
    assertThat(parsedResumeReader.findExtractedFields(parsedResumeIdOf(u.resumeId()))).isEmpty();
  }
}
