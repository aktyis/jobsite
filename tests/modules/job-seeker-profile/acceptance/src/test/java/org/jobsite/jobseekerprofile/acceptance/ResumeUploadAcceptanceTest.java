package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.DOCX;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.FIVE_MB;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.PDF;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.PNG;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.TXT;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore;
import org.jobsite.jobseekerprofile.acceptance.support.FakeDocumentStore.Stored;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsCommand;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.query.GetUploadRulesQuery;
import org.jobsite.jobseekerprofile.application.query.UploadRulesDto;
import org.jobsite.jobseekerprofile.contracts.events.ResumeUploaded;
import org.jobsite.jobseekerprofile.domain.model.ExtractedField;
import org.jobsite.jobseekerprofile.domain.model.ResumeId;
import org.jobsite.jobseekerprofile.domain.model.SeekerDocumentPurpose;
import org.jobsite.jobseekerprofile.domain.policy.UploadRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4 — CV upload through the {@code DocumentStore} port (US-09; INV-BC04-12, -17; G-XQ-21:
 * BC-03 is the single source of the limits; Q-BC04-PL-07, -08). The 415/413 bodies with {@code
 * allowedTypes}/{@code maxBytes} are asserted in {@code RestEndpointsIT}.
 */
@Tag("BC-04")
class ResumeUploadAcceptanceTest {

  private static final long ONE_MB = 1024L * 1024;

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private JobSeekerId activeSeeker() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.events.clear();
    return id;
  }

  @Test
  @DisplayName(
      "T-BC04-A08 AC-BC04-14 AC-BC04-16 a 1 MB PDF: store called once with purpose CV and the seeker as owner; current resume linked; #3 with the returned documentId and fileType PDF")
  void uploadPdf() {
    JobSeekerId id = activeSeeker();

    ResumeId resumeId = assertSuccess(jsp.upload(id, "cv-lina.pdf", PDF, ONE_MB));

    assertThat(jsp.documents.stored()).hasSize(1);
    Stored stored = jsp.documents.stored().get(0);
    assertThat(stored.purpose()).isEqualTo(SeekerDocumentPurpose.CV);
    assertThat(stored.owner()).isEqualTo(id);
    assertThat(stored.fileName()).isEqualTo("cv-lina.pdf");
    assertThat(stored.contentType()).isEqualTo(PDF);
    assertThat(stored.bytesRead()).as("the content stream is passed through").isPositive();
    assertThat(jsp.events.events())
        .containsExactly(new ResumeUploaded(id, resumeId.value(), stored.documentId(), "PDF"));
    assertThat(jsp.profile(id).currentResume().resumeId()).isEqualTo(resumeId);
    assertThat(jsp.profile(id).currentResume().documentId()).isEqualTo(stored.documentId());
  }

  @Test
  @DisplayName("AC-BC04-14 DOCX and TXT within the CV limit are accepted (#3 fileType DOCX / TXT)")
  void uploadDocxAndTxt() {
    JobSeekerId id = activeSeeker();

    assertSuccess(jsp.upload(id, "cv.docx", DOCX, ONE_MB));
    assertSuccess(jsp.upload(id, "cv.txt", TXT, 2048));

    assertThat(jsp.events.eventsOfType(ResumeUploaded.class))
        .extracting(ResumeUploaded::fileType)
        .containsExactly("DOCX", "TXT");
  }

  @Test
  @DisplayName(
      "T-BC04-A09 the document store is unavailable: _DOCUMENT_STORE_UNAVAILABLE (UNAVAILABLE), no current resume, no event")
  void storeUnavailable() {
    JobSeekerId id = activeSeeker();
    jsp.documents.setUnavailable(true);

    assertFailure(
        jsp.upload(id, "cv.pdf", PDF, ONE_MB),
        Codes.DOCUMENT_STORE_UNAVAILABLE,
        ErrorKind.UNAVAILABLE);

    assertThat(jsp.profile(id).currentResume()).isNull();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-15 INV-BC04-17 a PNG CV → _UNSUPPORTED_FILE_TYPE; a 5 MB + 1 byte PDF → _FILE_TOO_LARGE; both rejected before the store is called")
  void rejectedByPolicy() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.upload(id, "photo.png", PNG, ONE_MB),
        Codes.UNSUPPORTED_FILE_TYPE,
        ErrorKind.VALIDATION);
    assertFailure(
        jsp.upload(id, "big.pdf", PDF, FIVE_MB + 1), Codes.FILE_TOO_LARGE, ErrorKind.VALIDATION);

    assertThat(jsp.documents.stored()).isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName("AC-BC04-14 a PDF of exactly the BC-03 limit (5 MB) is accepted")
  void exactlyAtLimit() {
    JobSeekerId id = activeSeeker();

    assertSuccess(jsp.upload(id, "cv.pdf", PDF, FIVE_MB));
  }

  @Test
  @DisplayName(
      "AC-BC04-15 G-XQ-21 the limit comes from BC-03 only: with the port's CV rules changed to PDF ≤ 1 MB, a 2 MB PDF and a DOCX are rejected (no local constants)")
  void limitsFromPort() {
    JobSeekerId id = activeSeeker();
    jsp.documents.setRules(SeekerDocumentPurpose.CV, new UploadRules(List.of(PDF), ONE_MB));

    assertFailure(jsp.upload(id, "cv.pdf", PDF, 2 * ONE_MB), Codes.FILE_TOO_LARGE);
    assertFailure(jsp.upload(id, "cv.docx", DOCX, 1024), Codes.UNSUPPORTED_FILE_TYPE);
    assertSuccess(jsp.upload(id, "cv.pdf", PDF, ONE_MB));
  }

  @Test
  @DisplayName(
      "AC-BC04-17 INV-BC04-12 a second upload replaces the current resume, clears the previous resume's suggestions and decisions and publishes a new #3; the old document is kept (Q-BC04-PL-07)")
  void replace() {
    JobSeekerId id = activeSeeker();
    ResumeId r1 = jsp.givenResume(id, "cv-1.pdf");
    UUID parsed = UUID.fromString("00000000-0000-4000-a000-0000000000b1");
    UUID f1 = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
    UUID f2 = UUID.fromString("00000000-0000-4000-a000-0000000000f2");
    jsp.parsedResumes.givenFields(
        parsed,
        List.of(
            new ExtractedField(f1, "SKILL", "SQL", "SK-SQL", 91, false),
            new ExtractedField(f2, "SKILL", "Welding", "SK-WELDING", 40, true)));
    assertSuccess(jsp.deliverResumeParsed(id, r1, parsed, 2));
    assertSuccess(
        jsp.bus.send(new ApplyParseSuggestionsCommand(id, List.of(f1), List.of(), List.of())));
    DocumentId firstDocument = jsp.profile(id).currentResume().documentId();
    jsp.events.clear();

    ResumeId r2 = assertSuccess(jsp.upload(id, "cv-2.pdf", PDF, ONE_MB));

    assertThat(r2).isNotEqualTo(r1);
    assertThat(jsp.profile(id).currentResume().resumeId()).isEqualTo(r2);
    assertThat(jsp.profile(id).pendingSuggestions()).isEmpty();
    assertThat(jsp.profileReader.findParseDecisions(id, r1.value())).isEmpty();
    assertThat(jsp.profileReader.findParseDecisions(id, r2.value())).isEmpty();
    assertThat(jsp.events.eventsOfType(ResumeUploaded.class))
        .singleElement()
        .satisfies(e -> assertThat(e.resumeId()).isEqualTo(r2.value()));
    assertThat(jsp.documents.deleted()).doesNotContain(firstDocument);
  }

  @Test
  @DisplayName(
      "Q-BC04-PL-08 a PENDING_ACTIVATION seeker cannot upload (_NOT_ACTIVATED); a DEACTIVATED seeker can")
  void uploadByStatus() {
    JobSeekerId pending = jsp.givenRegistered(EMAIL, MOBILE);
    assertFailure(jsp.upload(pending, "cv.pdf", PDF, ONE_MB), Codes.NOT_ACTIVATED);

    JobSeekerId deactivated = jsp.givenActiveSeeker("d@example.ps", "+970599000333");
    assertSuccess(jsp.bus.send(new DeactivateJobSeekerCommand(deactivated, "break", false, true)));
    assertSuccess(jsp.upload(deactivated, "cv.pdf", PDF, ONE_MB));
  }

  @Test
  @DisplayName(
      "package §10 UploadResume in DELETION_REQUESTED → _INVALID_TRANSITION (INVALID_STATE), nothing stored")
  void uploadAfterDeletionRequest() {
    JobSeekerId id = activeSeeker();
    assertSuccess(jsp.requestDeletion(id));
    int before = jsp.documents.stored().size();

    assertFailure(
        jsp.upload(id, "cv.pdf", PDF, ONE_MB), Codes.INVALID_TRANSITION, ErrorKind.INVALID_STATE);

    assertThat(jsp.documents.stored()).hasSize(before);
  }

  @Test
  @DisplayName(
      "T-BC04-A27 AC-BC04-41 GetUploadRules returns exactly the port's (BC-03) rules per purpose; changed port values are returned unchanged")
  void uploadRules() {
    UploadRulesDto rules = assertSuccess(jsp.bus.ask(new GetUploadRulesQuery()));

    assertThat(rules.resume()).isEqualTo(FakeDocumentStore.CV_RULES);
    assertThat(rules.supplementary()).isEqualTo(FakeDocumentStore.SUPPLEMENTARY_RULES);

    UploadRules changed = new UploadRules(List.of(PDF), 2 * ONE_MB);
    jsp.documents.setRules(SeekerDocumentPurpose.CV, changed);
    assertThat(assertSuccess(jsp.bus.ask(new GetUploadRulesQuery())).resume()).isEqualTo(changed);
  }
}
